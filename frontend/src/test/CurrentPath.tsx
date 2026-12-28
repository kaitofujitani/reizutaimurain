// 今の URL を画面に出す。画面の移動を確かめるテストで使う
import { useLocation } from "react-router";

export function CurrentPath() {
  return <output data-testid="path">{useLocation().pathname}</output>;
}
