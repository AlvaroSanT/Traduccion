import type { Env } from "../index";
import type { Provider } from "./provider";

export const azure = (_env: Env): Provider => ({
  name: "azure",
  translate: async () => ({ kind: "error" }),
});
