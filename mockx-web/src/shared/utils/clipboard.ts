// HTTP 部署（非 secure context）下 navigator.clipboard 不存在（undefined）。
// 曾以隐藏 textarea + execCommand 兜底——2026-12-22 有头实测证伪：Edge/Chrome 新版 execCommand(copy)
// 返回 true 却不写入 OS 剪贴板（页面报「已复制」、Get-Clipboard 为空，真实用户点击同样失败）。
// 非 secure 下一律返回 false，由调用方走「全选 + 提示按 Ctrl+C」的诚实手动路径；
// secure（HTTPS/localhost）下 navigator.clipboard.writeText 才是唯一可信通道。
export async function copyText(text: string): Promise<boolean> {
  if (window.isSecureContext && navigator.clipboard) {
    try {
      await navigator.clipboard.writeText(text);
      return true;
    } catch {
      // secure 下偶发权限/焦点失败，走手动降级
    }
  }
  return false;
}
