import { useCallback, useEffect, useRef, useState } from "react";

/**
 * 表单草稿自动暂存（ux-interaction-guide「表单校验与容错」：
 * 关键表单默认本地草稿自动暂存并在返回时提示恢复，不做静默丢弃；
 * 草稿与当前数据版本不匹配时不静默覆盖）。
 *
 * 设计要点：
 * - 只在「新建」场景启用草稿（编辑已有对象时以服务端为准，避免旧草稿覆盖真实数据）；
 * - 草稿带 schemaVersion 与 savedAt，版本不匹配或过期（默认 7 天）即丢弃；
 * - 仅存非敏感字段由调用方决定（不传 token/密码这类内容）。
 */
const SCHEMA_VERSION = 1;
const MAX_AGE_MS = 7 * 24 * 60 * 60 * 1000;

export interface DraftEnvelope<T> {
  schemaVersion: number;
  savedAt: number;
  value: T;
}

export interface UseFormDraftOptions<T> {
  /** 草稿唯一键（含业务域与协议，避免不同表单互相覆盖） */
  key: string;
  /** 当前表单值 */
  value: T;
  /** 是否启用草稿（新建表单启用；编辑已有对象时关闭） */
  enabled: boolean;
  /** 防抖写入间隔，默认 800ms */
  debounceMs?: number;
}

export interface UseFormDraftResult<T> {
  /** 检测到的可恢复草稿；null 表示没有 */
  restorable: T | null;
  /** 采纳草稿（调用方自行 setV 后关闭提示） */
  accept: () => void;
  /** 丢弃草稿 */
  discard: () => void;
  /** 立即清除草稿（提交成功后调用） */
  clear: () => void;
}

function readDraft<T>(key: string): T | null {
  try {
    const raw = window.localStorage.getItem(key);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as DraftEnvelope<T>;
    if (!parsed || parsed.schemaVersion !== SCHEMA_VERSION || !parsed.savedAt) return null;
    if (Date.now() - parsed.savedAt > MAX_AGE_MS) {
      window.localStorage.removeItem(key);
      return null;
    }
    return parsed.value ?? null;
  } catch {
    return null;
  }
}

export function useFormDraft<T>({ key, value, enabled, debounceMs = 800 }: UseFormDraftOptions<T>): UseFormDraftResult<T> {
  // 首帧读取一次可恢复草稿（之后不再随 value 变化重置，避免把用户输入当草稿）；
  // enabled 翻转为真时（对话框挂载后才打开的场景）再读一次——restorable 初始化只跑一次，不能只靠它
  const [restorable, setRestorable] = useState<T | null>(() => (enabled ? readDraft<T>(key) : null));
  const timer = useRef<number | undefined>(undefined);
  const first = useRef(true);

  useEffect(() => {
    if (enabled) setRestorable((current) => (current === null ? readDraft<T>(key) : current));
  }, [enabled, key]);

  useEffect(() => {
    if (!enabled) return;
    // 跳过挂载首帧的写入：此时 value 就是初始空表单，没有暂存价值
    if (first.current) {
      first.current = false;
      return;
    }
    window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => {
      const envelope: DraftEnvelope<T> = { schemaVersion: SCHEMA_VERSION, savedAt: Date.now(), value };
      try {
        window.localStorage.setItem(key, JSON.stringify(envelope));
      } catch {
        // 配额满或隐私模式禁用存储时静默跳过：草稿是可用性增强，不阻断主流程
      }
    }, debounceMs);
    return () => window.clearTimeout(timer.current);
  }, [key, value, enabled, debounceMs]);

  const clear = useCallback(() => {
    window.clearTimeout(timer.current);
    try {
      window.localStorage.removeItem(key);
    } catch {
      // 同上：清除失败不影响主流程
    }
    setRestorable(null);
  }, [key]);

  const accept = useCallback(() => setRestorable(null), []);
  const discard = useCallback(() => clear(), [clear]);

  return { restorable, accept, discard, clear };
}
