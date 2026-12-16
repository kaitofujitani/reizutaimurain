// 画面には出さず、読み上げソフトにだけ読ませる文字（visually hidden）。
// aria-label は段落などには付けられない（ARIA 1.2）ので、読ませたい文字はこれで置く
import { Box } from "@mui/material";
import type { ElementType, ReactNode } from "react";

interface Props {
  children: ReactNode;
  /** 使う要素。既定は span（見出しなら "h1" など） */
  component?: ElementType;
}

export function VisuallyHidden({ children, component = "span" }: Props) {
  return (
    <Box component={component} sx={visuallyHidden}>
      {children}
    </Box>
  );
}

/** MUI の sx では width: 1 が 100% の意味になるので、"1px" と単位を付ける */
const visuallyHidden = {
  position: "absolute",
  width: "1px",
  height: "1px",
  margin: "-1px",
  padding: 0,
  border: 0,
  overflow: "hidden",
  clip: "rect(0 0 0 0)",
  whiteSpace: "nowrap",
} as const;
