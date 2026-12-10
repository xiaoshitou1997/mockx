import { Skeleton } from "@mui/material";
import { styled, type SxProps, type Theme } from "@mui/material/styles";

import { chartClasses } from "./classes";
import type { ChartType } from "./Chart";

const CIRCULAR_TYPES: ChartType[] = ["donut", "radialBar", "pie", "polarArea"];

/** 图表加载期骨架（apexcharts 按需加载）；圆形类图表用圆骨架。 */
export function ChartLoading({ type, sx }: { type: ChartType; sx?: SxProps<Theme> }) {
  return (
    <LoadingRoot className={chartClasses.loading} sx={sx}>
      <Skeleton
        variant="circular"
        sx={{ width: 1, height: 1, borderRadius: CIRCULAR_TYPES.includes(type) ? "50%" : "inherit" }}
      />
    </LoadingRoot>
  );
}

const LoadingRoot = styled("div")(() => ({
  top: 0,
  left: 0,
  width: "100%",
  zIndex: 9,
  height: "100%",
  overflow: "hidden",
  alignItems: "center",
  position: "absolute",
  borderRadius: "inherit",
  justifyContent: "center",
}));
