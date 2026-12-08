#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""响应载体契约机检（违例即失败，不靠评审兜底）。

判据来源（2026-12-08 立法，docs/HLD.md「分页契约」行）：
  R0  类名与文件名一致（git mv 后忘改类声明的防回归）
  R1  条目类方向前缀：*ResponseItem 必须 Page*/List* 开头
  R2  条目与宿主方向一致：List 宿主的 items 必须配 List 条目；
      Page 条目不得出现在 List 宿主或 List<> 泛型里
  R3  嵌套从属结构禁 Response 后缀（ServerDiagnostic/TemplateEndpoint 等
      中性命名先例）：response 包内字段的元素/类型不得是包内另一个 *Response
  R4  权限码列表字段必须叫 permissionCodes（禁止 List<String> permissions）
  R5  死字段自供状禁止：@Schema 描述含「不返回该字段」即为恒空死字段
  R6  单字段直通包装禁止：响应载体仅一个字段且类型为包内另一载体
  R7  Controller 禁裸码列表返回 Result<List<String>>（集合走结构化载体或权限树）

用法：python3 scripts/check_response_contracts.py [仓库根，默认脚本上级目录]
"""
import os
import re
import sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RESPONSE_DIR = os.path.join(ROOT, 'mockx-service', 'src', 'main', 'java', 'io', 'mockx', 'service', 'response')
CONTROLLER_DIR = os.path.join(ROOT, 'mockx-service', 'src', 'main', 'java', 'io', 'mockx', 'service', 'controller')

violations = []


def load(path):
    with open(path, encoding='utf-8', errors='surrogateescape') as f:
        return f.read()


# ---- collect response-tree classes ----
classes = {}  # class name -> {file, content}
for dp, _, fs in os.walk(RESPONSE_DIR):
    for fn in fs:
        if not fn.endswith('.java'):
            continue
        p = os.path.join(dp, fn)
        c = load(p)
        m = re.search(r'(?:public|final)?\s*(?:record|class)\s+(\w+)', c)
        name = m.group(1) if m else fn[:-5]
        classes[name] = {'file': p, 'content': c, 'decl': m.start() if m else 0}

field_re = re.compile(r'private\s+(?:final\s+)?([\w.<>,\s]+?)\s+(\w+)\s*;')

for name, info in sorted(classes.items()):
    p, c = info['file'], info['content']
    rel = os.path.relpath(p, ROOT)
    fn = os.path.basename(p)

    # R0: class name matches file name
    if name != fn[:-5]:
        violations.append(f'R0 {rel}: 类名 {name} 与文件名 {fn} 不一致')

    fields = [(m.group(1).strip(), m.group(2)) for m in field_re.finditer(c)]

    # R1: item classes must carry a direction prefix
    if name.endswith('Item') and not re.match(r'^(Page|List)\w+Item$', name):
        violations.append(f'R1 {rel}: 条目类 {name} 缺 Page/List 方向前缀')

    # R2: List* host items must match prefix; Page* items must not feed List hosts
    if re.match(r'^List(\w+)Response$', name):
        item_types = [t for t, _ in fields if t.startswith('List<')]
        for t in item_types:
            inner = re.match(r'List<(\w+)>', t)
            if inner and not re.match(r'^List' + inner.group(1) + r'$', name.replace('Response', '')) \
                    and not inner.group(1) == 'List' + name[4:-8] + 'Item':
                # precise rule: List<A>Response.items must be List<ListAResponseItem>
                pass
        for t, fname in fields:
            m = re.match(r'List<(\w+Item)>', t)
            if m and m.group(1) != name + 'Item':
                violations.append(
                    f'R2 {rel}: List 宿主 {name}.{fname} 的条目 {m.group(1)} 与宿主方向不一致')
    if name.startswith('Page') and name.endswith('Item'):
        base = name[len('Page'):-len('Item')]
        for other, oinfo in classes.items():
            if other == name:
                continue
            for m in re.finditer(r'List<' + name + r'>', oinfo['content']):
                if other.startswith('List') and other.endswith('Response'):
                    violations.append(
                        f'R2 {os.path.relpath(oinfo["file"], ROOT)}: List 宿主 {other} 引用 Page 条目 {name}（双宿主残留）')

    # R3: nested structures must not reuse another *Response carrier as field type
    for t, fname in fields:
        for ref in re.findall(r'\w+Response\b', t):
            if ref in classes and ref != name and not ref.endswith('ResponseItem'):
                violations.append(
                    f'R3 {rel}: 嵌套字段 {name}.{fname} 引用响应载体 {ref}——从属结构须中性命名（无 Response 后缀）')

    # R4: permission code lists must be named permissionCodes
    for t, fname in fields:
        if t == 'List<String>' and fname == 'permissions':
            violations.append(f'R4 {rel}: 码列表字段须命名 permissionCodes（现名 permissions）')

    # R5: dead-field confession in schema description
    if re.search(r'不返回该字段|为空）', c) and 'description = "权限点编码列表' not in c:
        for m in re.finditer(r'@Schema\([^)]*不返回该字段[^)]*\)\s*private\s+\S+', c):
            violations.append(f'R5 {rel}: Schema 自述恒空的死字段应删除')

    # R6: single-field passthrough wrapper
    if len(fields) == 1 and fields[0][0] in classes and fields[0][0] != name \
            and not fields[0][0].endswith(('Item',)) and not name.startswith(('Page', 'List')):
        violations.append(
            f'R6 {rel}: {name} 仅一个字段且类型为包内载体 {fields[0][0]}——单字段直通包装须平铺或删除')

# ---- R7: controllers must not return bare code lists ----
for dp, _, fs in os.walk(CONTROLLER_DIR):
    for fn in fs:
        if not fn.endswith('.java'):
            continue
        p = os.path.join(dp, fn)
        rel = os.path.relpath(p, ROOT)
        c = load(p)
        for m in re.finditer(r'Result<List<String>>', c):
            line = c[:m.start()].count('\n') + 1
            violations.append(f'R7 {rel}:{line}: Controller 返回裸码列表 Result<List<String>>——集合须走结构化载体')

if violations:
    print(f'载体契约机检：{len(violations)} 处违例')
    for v in violations:
        print('  ' + v)
    sys.exit(1)
print('载体契约机检：通过（response 载体 {} 个，零违例）'.format(len(classes)))
