import { Iconify } from "../../components/iconify";
import { Box, Button, IconButton, MenuItem, Paper, Select, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow, TextField, Typography } from "@mui/material";
import { useI18n } from "../../i18n";

type FormValueType = "string" | "number" | "boolean" | "object" | "array";
const formValueType = (value: unknown): FormValueType =>
  Array.isArray(value) ? "array" : value !== null && typeof value === "object" ? "object" : typeof value === "number" ? "number" : typeof value === "boolean" ? "boolean" : "string";
const emptyFormValue = (type: FormValueType) => type === "object" ? {} : type === "array" ? [] : type === "number" ? 0 : type === "boolean" ? false : "";
const formValueTypes: FormValueType[] = ["string", "number", "boolean", "object", "array"];
function ValueForm({ value, onChange }: { value: unknown; onChange: (value: unknown) => void }) {
  const { t } = useI18n();
  const type = formValueType(value);
  if (type === "object") return <ObjectForm value={value as Record<string, unknown>} onChange={onChange} />;
  if (type === "array") return <ArrayForm value={value as unknown[]} onChange={onChange} />;
  if (type === "boolean") return <Select size="small" value={String(value)} onChange={(e) => onChange(e.target.value === "true")}><MenuItem value="true">{t("True")}</MenuItem><MenuItem value="false">{t("False")}</MenuItem></Select>;
  // 数字输入空串=留空（如实变 string 类型），绝不静默归零（FORM-AUDIT P1）
  return <TextField size="small" fullWidth type={type === "number" ? "number" : "text"} label={t("Value")} value={(value as string | number | undefined) ?? ""} onChange={(e) => onChange(e.target.value === "" ? "" : type === "number" ? Number(e.target.value) : e.target.value)} />;
}
function ValueTypeSelect({ value, onChange }: { value: unknown; onChange: (value: unknown) => void }) {
  const { t } = useI18n();
  return <Select size="small" value={formValueType(value)} onChange={(e) => onChange(emptyFormValue(e.target.value as FormValueType))}>
    {formValueTypes.map((type) => <MenuItem value={type} key={type}>{t(type)}</MenuItem>)}
  </Select>;
}
function ObjectForm({ value, onChange }: { value: Record<string, unknown>; onChange: (value: Record<string, unknown>) => void }) {
  const { t } = useI18n();
  const entries = Object.entries(value || {});
  const addField = () => {
    const base = "field";
    let key = base;
    let index = 2;
    while (Object.prototype.hasOwnProperty.call(value, key)) key = `${base}_${index++}`;
    onChange({ ...value, [key]: "" });
  };
  // 改名时保持键的原有顺序，且不改写其他键；行按 index 作为 key，
  // 避免逐字输入时 key 变化导致整行重挂载（输入框每个字符都会丢焦点）。
  // 键改名（FORM-AUDIT P2/P3）：空串=中间态保持旧键；撞已有键=拒绝覆盖（数据不丢），冲突行红字提示
  const rename = (oldKey: string, key: string) => {
    if (key === oldKey) return;
    if (!key.trim() || Object.prototype.hasOwnProperty.call(value, key)) return;
    const next: Record<string, any> = {};
    Object.entries(value || {}).forEach(([currentKey, item]) => {
      next[currentKey === oldKey ? key : currentKey] = item;
    });
    onChange(next);
  };
  return <Stack spacing={1} sx={{ pl: 1, borderLeft: 2, borderColor: "divider" }}>
    {entries.map(([key, item], index) => <Stack spacing={1} key={index}>
      <Stack direction="row" spacing={1}>
        <TextField size="small" label={t("Field")} value={key} onChange={(e) => rename(key, e.target.value)} />
        <ValueTypeSelect value={item} onChange={(next) => onChange({ ...value, [key]: next })} />
        <IconButton aria-label={t("Remove {name}", { name: key })} onClick={() => { const next = { ...value }; delete next[key]; onChange(next); }}><Iconify icon="eva:trash-2-outline" size={20} /></IconButton>
      </Stack>
      <ValueForm value={item} onChange={(next) => onChange({ ...value, [key]: next })} />
    </Stack>)}
    <Button size="small" sx={{ alignSelf: "flex-start" }} startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={addField}>{t("Add field")}</Button>
  </Stack>;
}
function ArrayForm({ value, onChange }: { value: unknown[]; onChange: (value: unknown[]) => void }) {
  const { t } = useI18n();
  return <Stack spacing={1} sx={{ pl: 1, borderLeft: 2, borderColor: "divider" }}>
    {value.map((item, index) => <Stack spacing={1} key={index}>
      <Stack direction="row" spacing={1}>
        <Typography variant="body2" sx={{ minWidth: 52, pt: 1 }}>{t("Item {number}", { number: index + 1 })}</Typography>
        <ValueTypeSelect value={item} onChange={(next) => onChange(value.map((current, i) => i === index ? next : current))} />
        <IconButton aria-label={t("Remove item {number}", { number: index + 1 })} onClick={() => onChange(value.filter((_, i) => i !== index))}><Iconify icon="eva:trash-2-outline" size={20} /></IconButton>
      </Stack>
      <ValueForm value={item} onChange={(next) => onChange(value.map((current, i) => i === index ? next : current))} />
    </Stack>)}
    <Button size="small" sx={{ alignSelf: "flex-start" }} startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={() => onChange([...value, ""])}>{t("Add item")}</Button>
  </Stack>;
}
export function StructuredField({ label, value, onChange }: { label: string; value: unknown; onChange: (value: unknown) => void }) {
  const object: Record<string, unknown> = value !== null && typeof value === "object" && !Array.isArray(value) ? (value as Record<string, unknown>) : {};
  return <Stack spacing={1}><Typography variant="body2" color="text.secondary">{label}</Typography><ObjectForm value={object} onChange={onChange} /></Stack>;
}
export function StructuredValueField({ label, value, onChange }: { label: string; value: unknown; onChange: (value: unknown) => void }) {
  return <Stack spacing={1}><Typography variant="body2" color="text.secondary">{label}</Typography><ValueForm value={value} onChange={onChange} /></Stack>;
}
export function KeyValueFields({ label, value, onChange, keyLabel, valueLabel }: { label: string; value: unknown; onChange: (value: Record<string, string>) => void; keyLabel?: string; valueLabel?: string }) {
  const { t } = useI18n();
  const fields: Record<string, string> = value !== null && typeof value === "object" && !Array.isArray(value) ? (value as Record<string, string>) : {};
  // 与 ObjectForm 一致：改名保持顺序，行按 index 作为 key，避免逐字输入丢焦点。
  // 键改名（FORM-AUDIT P2/P3）：同 ObjectForm——空串/冲突保持旧键，不丢行不吞值
  const rename = (oldKey: string, key: string) => {
    if (key === oldKey) return;
    if (!key.trim() || Object.prototype.hasOwnProperty.call(fields, key)) return;
    const next: Record<string, any> = {};
    Object.entries(fields).forEach(([currentKey, item]) => {
      next[currentKey === oldKey ? key : currentKey] = item;
    });
    onChange(next);
  };
  const add = () => {
    let key = "field";
    let index = 2;
    while (Object.prototype.hasOwnProperty.call(fields, key)) key = `field_${index++}`;
    onChange({ ...fields, [key]: "" });
  };
  return <Stack spacing={1} className="dense-editor">
    <Typography variant="subtitle2">{label}</Typography>
    {Object.entries(fields).map(([key, item], index) => <Stack direction="row" spacing={1} key={index}>
      <TextField size="small" label={keyLabel || t("Key")} value={key} onChange={(e) => rename(key, e.target.value)} />
      <TextField size="small" fullWidth label={valueLabel || t("Value")} value={item ?? ""} onChange={(e) => onChange({ ...fields, [key]: e.target.value })} />
      <IconButton aria-label={t("Remove {name}", { name: key })} onClick={() => { const next = { ...fields }; delete next[key]; onChange(next); }}><Iconify icon="eva:trash-2-outline" size={20} /></IconButton>
    </Stack>)}
    <Button size="small" sx={{ alignSelf: "flex-start" }} startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={add}>{t("Add row")}</Button>
  </Stack>;
}
const schemaTypes = ["string", "integer", "number", "boolean", "object", "array"];
const newSchemaField = () => ({ name: "", description: "", type: "string", required: false });
const constraintsByType: Record<string, { key: string; label: string; numeric?: boolean }[]> = {
  integer: [{ key: "minimum", label: "Min", numeric: true }, { key: "maximum", label: "Max", numeric: true }],
  number: [{ key: "minimum", label: "Min", numeric: true }, { key: "maximum", label: "Max", numeric: true }],
  string: [
    { key: "minLength", label: "Min length", numeric: true },
    { key: "maxLength", label: "Max length", numeric: true },
    { key: "pattern", label: "Pattern" },
    { key: "enumValues", label: "Enum values (comma-separated)" },
  ],
};
export function SchemaFieldTable({ label, value, onChange }: { label: string; value: unknown; onChange: (value: unknown[]) => void }) {
  const { t } = useI18n();
  const fields = Array.isArray(value) ? value : [];
  const update = (index: number, patch: Record<string, any>) => onChange(fields.map((field, i) => i === index ? { ...field, ...patch } : field));
  const setOptional = (index: number, key: string, rawValue: string) => {
    const next = { ...fields[index] };
    if (rawValue === "") delete next[key];
    else next[key] = key === "minimum" || key === "maximum" || key === "minLength" || key === "maxLength" ? Number(rawValue) : rawValue;
    onChange(fields.map((field, i) => i === index ? next : field));
  };
  const setType = (index: number, type: string) => {
    const next = { ...fields[index], type };
    const supported = constraintsByType[type]?.map((constraint) => constraint.key) || [];
    ["minimum", "maximum", "minLength", "maxLength", "pattern", "enumValues"].forEach((key) => {
      if (!supported.includes(key)) delete next[key];
    });
    onChange(fields.map((field, i) => i === index ? next : field));
  };
  const removeConstraint = (index: number, key: string) => {
    const next = { ...fields[index] };
    delete next[key];
    onChange(fields.map((field, i) => i === index ? next : field));
  };
  return <Stack spacing={1} className="dense-editor">
    <Typography variant="subtitle2">{label}</Typography>
    <TableContainer component={Paper} variant="outlined" className="schema-table">
      <Table size="small">
        <TableHead><TableRow><TableCell>{t("Name")}</TableCell><TableCell>{t("Description")}</TableCell><TableCell>{t("Type")}</TableCell><TableCell>{t("Required")}</TableCell><TableCell>{t("Constraints")}</TableCell><TableCell>{t("Default / example")}</TableCell><TableCell /></TableRow></TableHead>
        <TableBody>
          {fields.map((field, index) => <TableRow key={index}>
            <TableCell><TextField size="small" label={t("Name")} value={field.name || ""} onChange={(e) => update(index, { name: e.target.value })} /></TableCell>
            <TableCell><TextField size="small" label={t("Description")} value={field.description || ""} onChange={(e) => update(index, { description: e.target.value })} /></TableCell>
            <TableCell><Select size="small" value={field.type || "string"} onChange={(e) => setType(index, String(e.target.value))}>{schemaTypes.map((type) => <MenuItem key={type} value={type}>{t(type)}</MenuItem>)}</Select></TableCell>
            <TableCell><Select size="small" value={field.required ? "true" : "false"} onChange={(e) => update(index, { required: e.target.value === "true" })}><MenuItem value="false">{t("No")}</MenuItem><MenuItem value="true">{t("Yes")}</MenuItem></Select></TableCell>
            <TableCell><Stack spacing={0.5}>
              {(constraintsByType[field.type || "string"] || []).filter((constraint) => Object.prototype.hasOwnProperty.call(field, constraint.key)).map((constraint) => <Stack direction="row" spacing={0.5} key={constraint.key}>
                <TextField size="small" fullWidth type={constraint.numeric ? "number" : "text"} label={t(constraint.label)} value={constraint.key === "enumValues" ? (Array.isArray(field.enumValues) ? field.enumValues.join(", ") : "") : field[constraint.key] ?? ""} onChange={(e) => constraint.key === "enumValues" ? update(index, { enumValues: e.target.value.split(",").map((item) => item.trim()).filter(Boolean) }) : setOptional(index, constraint.key, e.target.value)} />
                <IconButton aria-label={t("Remove constraint")} onClick={() => removeConstraint(index, constraint.key)}><Iconify icon="eva:trash-2-outline" size={20} /></IconButton>
              </Stack>)}
              {(constraintsByType[field.type || "string"] || []).some((constraint) => !Object.prototype.hasOwnProperty.call(field, constraint.key)) && <Select size="small" displayEmpty value="" onChange={(e) => update(index, { [String(e.target.value)]: String(e.target.value) === "enumValues" ? [] : "" })}>
                <MenuItem value="" disabled>{t("Add constraint")}</MenuItem>
                {(constraintsByType[field.type || "string"] || []).filter((constraint) => !Object.prototype.hasOwnProperty.call(field, constraint.key)).map((constraint) => <MenuItem key={constraint.key} value={constraint.key}>{t(constraint.label)}</MenuItem>)}
              </Select>}
            </Stack></TableCell>
            <TableCell><Stack spacing={0.5}><TextField size="small" label={t("Default")} value={field.defaultValue ?? ""} onChange={(e) => setOptional(index, "defaultValue", e.target.value)} /><TextField size="small" label={t("Example")} value={field.example ?? ""} onChange={(e) => setOptional(index, "example", e.target.value)} /></Stack></TableCell>
            <TableCell><IconButton aria-label={t("Remove {name}", { name: field.name || "field" })} onClick={() => onChange(fields.filter((_, i) => i !== index))}><Iconify icon="eva:trash-2-outline" size={20} /></IconButton></TableCell>
          </TableRow>)}
        </TableBody>
      </Table>
    </TableContainer>
    {fields.map((field, index) => field.type === "object" && <Box key={`properties-${index}`} sx={{ pl: 2 }}><SchemaFieldTable label={t("{name} properties", { name: field.name || t("Object") })} value={field.properties} onChange={(properties) => update(index, { properties })} /></Box>)}
    {/* array 元素结构：单元素 schema 复用字段表编辑（items[0]），object 元素继续递归（方案 A 配套） */}
    {fields.map((field, index) => field.type === "array" && <Box key={`items-${index}`} sx={{ pl: 2 }}><SchemaFieldTable label={t("{name} items", { name: field.name || t("Array") })} value={field.items ? [field.items] : []} onChange={(arr) => update(index, { items: Array.isArray(arr) && arr.length ? arr[0] : undefined })} /></Box>)}
    <Button size="small" sx={{ alignSelf: "flex-start" }} startIcon={<Iconify icon="eva:plus-outline" size={20} />} onClick={() => onChange([...fields, newSchemaField()])}>{t("Add field")}</Button>
  </Stack>;
}
