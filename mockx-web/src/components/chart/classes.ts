/**
 * 图表模块的稳定类名（同开源版 material-kit-react (MIT) src/components/chart/classes.ts）。
 * 皮肤与 e2e 门禁按这些类名定位，不依赖 emotion 生成的随机类名。
 */
export const chartClasses = {
  root: "chart__root",
  loading: "chart__loading",
  legends: {
    root: "chart__legends__root",
    item: {
      wrap: "chart__legends__item__wrap",
      root: "chart__legends__item__root",
      dot: "chart__legends__item__dot",
      icon: "chart__legends__item__icon",
      label: "chart__legends__item__label",
      value: "chart__legends__item__value",
    },
  },
};
