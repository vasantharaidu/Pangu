import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const tokens = JSON.parse(fs.readFileSync(path.join(root, "design-system/pangu.tokens.json"), "utf8"));
const css = `:root {
  color-scheme: dark;
  --pangu-brand-deep: ${tokens.brand.deepTeal};
  --pangu-brand-teal: ${tokens.brand.teal};
  --pangu-brand-gold: ${tokens.brand.gold};
  --pangu-brand-ivory: ${tokens.brand.ivory};
  --pangu-bg: ${tokens.surfaces.darkBackground};
  --pangu-surface: ${tokens.surfaces.darkSurface};
  --pangu-surface-raised: ${tokens.surfaces.darkElevated};
  --pangu-text: ${tokens.text.darkPrimary};
  --pangu-text-muted: ${tokens.text.darkSecondary};
  --pangu-positive: ${tokens.semantic.positive};
  --pangu-negative: ${tokens.semantic.negative};
  --pangu-warning: ${tokens.semantic.warning};
  --pangu-info: ${tokens.semantic.info};
  --pangu-radius-card: ${tokens.shape.cardRadius}px;
  --pangu-radius-large: ${tokens.shape.largeRadius}px;
  --pangu-radius-control: ${tokens.shape.controlRadius}px;
  --pangu-motion-standard: ${tokens.motion.standardMs}ms;
  --pangu-motion-emphasized: ${tokens.motion.emphasizedMs}ms;
}
`;
const toArgb = (hex) => `0xFF${hex.replace("#", "").toUpperCase()}`;
const kotlin = `package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Generated from design-system/pangu.tokens.json. Do not edit by hand.
 */
object PanguBrandTokens {
    val DeepTeal = Color(${toArgb(tokens.brand.deepTeal)})
    val Teal = Color(${toArgb(tokens.brand.teal)})
    val Gold = Color(${toArgb(tokens.brand.gold)})
    val Ivory = Color(${toArgb(tokens.brand.ivory)})
    val Positive = Color(${toArgb(tokens.semantic.positive)})
    val Negative = Color(${toArgb(tokens.semantic.negative)})
    val Warning = Color(${toArgb(tokens.semantic.warning)})
    val Info = Color(${toArgb(tokens.semantic.info)})
}
`;
const xml = `<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="pangu_deep_teal">${tokens.brand.deepTeal}</color>
    <color name="pangu_teal">${tokens.brand.teal}</color>
    <color name="pangu_gold">${tokens.brand.gold}</color>
    <color name="pangu_ivory">${tokens.brand.ivory}</color>
    <color name="pangu_positive">${tokens.semantic.positive}</color>
    <color name="pangu_negative">${tokens.semantic.negative}</color>
    <color name="pangu_warning">${tokens.semantic.warning}</color>
    <color name="pangu_info">${tokens.semantic.info}</color>
</resources>
`;
const outputs = new Map([
  ["web/src/design-tokens.css", css],
  ["app/src/main/java/com/example/ui/theme/PanguBrandTokens.kt", kotlin],
  ["app/src/main/res/values/pangu_colors.xml", xml],
]);
const check = process.argv.includes("--check");
let stale = [];
for (const [relative, content] of outputs) {
  const target = path.join(root, relative);
  const current = fs.existsSync(target) ? fs.readFileSync(target, "utf8") : null;
  if (current !== content) {
    stale.push(relative);
    if (!check) {
      fs.mkdirSync(path.dirname(target), { recursive: true });
      fs.writeFileSync(target, content);
    }
  }
}
if (check && stale.length) {
  console.error("Pangu design tokens are out of sync:", stale.join(", "));
  process.exit(1);
}
if (check) console.log("Pangu design tokens are synchronized.");
else console.log("Generated Pangu design tokens:", [...outputs.keys()].join(", "));
