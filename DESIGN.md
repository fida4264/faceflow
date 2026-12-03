---
name: "FaceFlow Adaptive Material 3"
description: "Flagship Material 3 Android design system for FaceFlow hands-free facial gesture control with adaptive Light & Dark parity and iOS-inspired fluid spring motion."
---

## Overview

FaceFlow is a flagship Android utility for hands-free facial gesture phone control. The interface balances clinical biometric precision with calm, tactile approachability—combining Material 3 structural clarity, generous squircle geometry, and iOS-inspired fluid spring physics.

- **Brand Personality:** Calm, precise, effortless, privacy-first.
- **Design Style:** Adaptive Material 3 + Frosted Glassmorphism (in Dark Mode) and Elevated Porcelain (in Light Mode), anchored by soft radial telemetry auras and floating pill navigation.

## Colors

FaceFlow uses an adaptive dual-theme palette with strict Light and Dark parity. Emerald signifies active tracking and verified biometric states; Cyan signifies interactive controls, calibration, and gesture mapping accents.

- **Dark Mode:** Deep obsidian-slate canvas (`#090D16`), elevated translucent glass cards (`#131B2E` at 85% opacity with `1px` `#243049` border), vibrant emerald active state (`#10B981`), electric cyan accents (`#38BDF8`), crisp off-white text (`#F8FAFC`), and muted slate captions (`#94A3B8`).
- **Light Mode:** Soft alabaster-porcelain canvas (`#F8FAFC`), pure frosted white cards (`#FFFFFF` with `1px` `#E2E8F0` border and soft ambient shadow), deep emerald active state (`#059669`), ocean-cyan accents (`#0284C7`), rich slate-ink text (`#0F172A`), and cool gray captions (`#64748B`).

```yaml
colors:
  emerald-active: "#10B981"
  emerald-deep: "#059669"
  cyan-electric: "#38BDF8"
  cyan-ocean: "#0284C7"
  amber-pending: "#F59E0B"
  danger-rose: "#EF4444"
  light:
    background: "#F8FAFC"
    on-background: "#0F172A"
    surface: "#FFFFFF"
    on-surface: "#0F172A"
    surface-variant: "#F1F5F9"
    on-surface-variant: "#627188"
    outline: "#E2E8F0"
    primary: "#0369A1"
    on-primary: "#FFFFFF"
    primary-container: "#E0F2FE"
    on-primary-container: "#001D31"
    secondary: "#047857"
    on-secondary: "#FFFFFF"
    secondary-container: "#D1FAE5"
    on-secondary-container: "#002114"
    error: "#BA1A1A"
    on-error: "#FFFFFF"
  dark:
    background: "#090D16"
    on-background: "#F8FAFC"
    surface: "#131B2E"
    on-surface: "#F8FAFC"
    surface-variant: "#1A243B"
    on-surface-variant: "#94A3B8"
    outline: "#243049"
    primary: "#38BDF8"
    on-primary: "#001D31"
    primary-container: "#003351"
    on-primary-container: "#CCE5FF"
    secondary: "#10B981"
    on-secondary: "#002114"
    secondary-container: "#003825"
    on-secondary-container: "#85F8C4"
    error: "#FF5449"
    on-error: "#410002"
```

## Typography

A clean geometric sans-serif hierarchy pairs **Wix Madefor Display** for wordmarks and 24sp SemiBold headers with **Instrument Sans** for 16sp Medium card titles, 13sp Regular captions, and interactive controls. **Spline Sans Mono** is reserved for biometric thresholds and telemetry values.

```yaml
typography:
  headline-lg:
    fontFamily: "Wix Madefor Display"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 34px
    letterSpacing: -0.4px
  headline-md:
    fontFamily: "Wix Madefor Display"
    fontSize: 24px
    fontWeight: 600
    lineHeight: 30px
    letterSpacing: -0.25px
  title-lg:
    fontFamily: "Instrument Sans"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: -0.1px
  title-md:
    fontFamily: "Instrument Sans"
    fontSize: 16px
    fontWeight: 500
    lineHeight: 22px
    letterSpacing: 0px
  body-md:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 20px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Instrument Sans"
    fontSize: 13px
    fontWeight: 400
    lineHeight: 18px
    letterSpacing: 0.1px
  label-lg:
    fontFamily: "Instrument Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 18px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Instrument Sans"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.2px
  mono-sm:
    fontFamily: "Spline Sans Mono"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0px
```

## Layout & Spacing

Mobile-first Android layout (`390px` viewport) built on a 4px base grid with generous `20px` outer screen margins, `16px` vertical card spacing, and bottom clearance for the floating pill navigation bar.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  page-margin: 20px
  card-gap: 16px
```

## Elevation & Depth

- **Dark Mode:** Translucent frosted glass cards (`bg-dark-surface/85 backdrop-blur-xl`) with crisp `1px` `border-dark-outline` (`#243049`) and subtle inner top-edge specular highlight. Active power button emits a soft layered emerald radial aura.
- **Light Mode:** Pure frosted white cards (`bg-light-surface`) with `1px` `border-light-outline` (`#E2E8F0`) and soft diffused ambient shadow (`0 8px 24px -4px rgba(15, 23, 42, 0.06)`). Floating bottom pill navigation bar uses frosted backdrop blur with elevated ambient shadow.

## Shapes

Generous squircle corner radii give cards and interactive containers a friendly, fluid hardware-like feel: `24px`–`28px` for primary cards, `16px`–`20px` for nested bento tiles and rows, and `9999px` full pills for switches, action selectors, status badges, and the floating bottom navigation bar.

```yaml
rounded:
  sm: 8px
  DEFAULT: 16px
  md: 20px
  lg: 24px
  xl: 28px
  full: 9999px
```

## Motion & Micro-interaction

Inspired by iOS fluid spring physics, interactive transitions use an expressive overshoot curve (`cubic-bezier(0.34, 1.56, 0.64, 1)`) for sliding pill indicators, segmented switches, and power aura ripples. Accordions and drawers use a smooth decelerating curve. Only `transform`, `opacity`, and color properties animate.

```yaml
motion:
  spring-snappy:
    duration: 280ms
    delay: 0ms
    timingFunction: cubic-bezier(0.34, 1.56, 0.64, 1)
  spring-gentle:
    duration: 360ms
    delay: 0ms
    timingFunction: cubic-bezier(0.22, 1, 0.36, 1)
  state-change:
    duration: 150ms
    delay: 0ms
    timingFunction: ease-out
```

## Voice & Content Strategy

- **Tone:** Direct, calm, reassuring, and jargon-free. Biometric privacy is communicated plainly ("On-device only").
- **Capitalisation:** Title Case for navigation tabs, card headers, and button labels; Sentence case for helper subtitles and status descriptions.
- **Terminology:** Consistent gesture names (`Eyebrow Raise`, `Cheek Puff`, `Head Left`, `Head Right`, `Look-Away Auto-Pause`) and clear action verbs (`Run Guided Calibration`, `Enroll New Face`, `Reset Defaults`).

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Slider** → `@components/slider.html` — `slider-continuous`, `slider-discrete`, `slider-range`
- **Tabs** → `@components/tabs.html` — `tabs-horizontal`, `tabs-with-icon`
- **Toggle** → `@components/toggle.html` — `toggle-standard`, `toggle-label`, `toggle-description`
