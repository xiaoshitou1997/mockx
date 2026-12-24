import { InputAdornment, TextField } from "@mui/material";
import { ReactNode } from "react";
import { Iconify } from "../../components/iconify";

/**
 * 工具栏筛选字段统一组件（十维③区块层，2026-12-16 组件级收口）：
 * 宽度/截断规格走全局 .toolbar-search/.toolbar-select 规范，此前三页各写一份。
 */

/** 工具栏搜索框：placeholder+放大镜图标（placeholder 搜索规范 §表单） */
export function ToolbarSearch({ placeholder, value, onChange, ariaLabel }: {
  placeholder: string;
  value: string;
  onChange: (value: string) => void;
  ariaLabel: string;
}) {
  return (
    <TextField
      placeholder={placeholder}
      value={value}
      onChange={(event) => onChange(event.target.value)}
      className="toolbar-search"
      slotProps={{
        input: { startAdornment: <InputAdornment position="start"><Iconify icon="eva:search-outline" size={20} sx={{ color: "text.disabled" }} /></InputAdornment> },
        htmlInput: { "aria-label": ariaLabel },
      }}
    />
  );
}

/** 工具栏筛选下拉：200px 统一宽，选项由调用方给（MenuItem children） */
export function ToolbarSelect({ label, value, onChange, children, renderValue, disabled, ariaLabel }: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  children: ReactNode;
  renderValue?: (value: string) => ReactNode;
  /** 二级联动禁用态（如未选资源时的事件下拉） */
  disabled?: boolean;
  ariaLabel?: string;
}) {
  return (
    <TextField
      select
      className="toolbar-select"
      label={label}
      value={value}
      disabled={disabled}
      onChange={(event) => onChange(event.target.value)}
      SelectProps={{
        renderValue: renderValue as (value: unknown) => ReactNode,
        inputProps: { "aria-label": ariaLabel },
        // 菜单视口约束（边界规范 §二弹层）：选项多时内部滚动，不溢出视口
        MenuProps: { PaperProps: { sx: { maxHeight: 480, overflowY: "auto" } } },
      }}
    >
      {children}
    </TextField>
  );
}
