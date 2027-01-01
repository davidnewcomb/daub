# Claude Reports

After telling Claude to do something it gave a report about it.
These are the relevent ones.

## The name

It means the thing. To daub is to apply paint in rough, bold strokes. It's an ordinary English word for painting without precision, which is a fair description of a 16-tool bitmap editor — and mildly self-deprecating in a way that suits a paint accessory rather than a serious image editor.

## After first build

Daub is built and working in /Users/djn/Development/Paint-For-Mac — a Swing paint program with the classic accessory layout (tool box left, colour box bottom, canvas in the middle). I gave it its own name and drew every icon in code rather than copying Microsoft's artwork; the functionality is the standard paint-program tool set.

Run it: ./run.sh (or ./run.sh picture.png). ./package.sh produced dist/Daub.app with a generated icon — verified it launches clean.

What's in it:

- 16 tools — free-form & rectangular select, eraser (right-drag is a colour eraser), flood fill, eyedropper, magnifier, pencil, brush (4 nibs), airbrush, text, line, curve, rectangle, rounded rectangle, ellipse, polygon.
- Two-colour drawing — left button paints the primary colour, right button the background, for every tool. Shapes do outline / outline+fill / solid fill.
- Selections that lift off the canvas, move, resize by handles, Ctrl-drag to copy, arrow-key nudge, and a transparent mode that drops background-coloured pixels.
- In-place text editing — drag a box, type into it, font controls in the options strip, rasterised on commit.
- Image menu — flip/rotate, stretch & skew, resample, attributes, invert, greyscale, crop to selection; plus 30-step undo/redo, system-clipboard cut/copy/paste, zoom to 12× with a pixel grid, canvas-edge resize handles, and drag-and-drop file opening.

Verification: ./test.sh drives every tool headlessly (23 assertions on actual pixel values — drawing, undo/redo, fill containment, selection lift/stamp, image ops) and writes out/smoke.png. I also rendered the live window to confirm layout and on-canvas results; that render is docs/screenshot.png, embedded in the README.

Two judgement calls worth flagging: anti-aliasing defaults off so strokes are crisp like a classic paint app (toggle in Image ▸ Smooth edges), and the curve tool commits automatically after the second bend rather than waiting for a confirm click.

## Change to View menu

View
  (•) Actual Size        ⌘1
  ( ) Full Page          ⌘0
  ( ) Full Height
  ( ) Full Width
  ─────────
  ( ) 2×  4×  6×  8×  12×
  ─────────
  [ ] Show pixel grid …

All four are one radio group with the fixed magnifications, so picking any one clears the others — the old 1× item is gone, replaced by Actual Size at the head of the group.

The fit modes needed real work under the hood: zoom was an int, which can only ever enlarge. I converted the canvas to a fractional double scale (getZoom() → getScale(), so the compiler found every call site) and added a Fit mode that's recomputed from the viewport rather than stored as a one-off number. That means:

- Full Page / Full Height / Full Width stay fitted — they re-apply when the window is resized or when the picture's size changes (rotate, attributes, crop, open).
- Picking a fixed zoom, or using the magnifier or ⌘-wheel, drops the fit mode back to NONE.
- The status bar shows a percentage now (44%) instead of 1×, since the scale is no longer a whole number.
- Downscaled views render bilinear while zoomed-in views stay nearest-neighbour, so shrunk pictures don't alias but pixel editing stays crisp.
- A convergence guard (|new − old| < 0.0005) stops the fit/scrollbar feedback loop where appearing scrollbars shrink the viewport, which re-fits, which… — Full Width on a tall picture settles after the vertical scrollbar appears.

Verified with a new test/FitTest.java that drives the real menu items against a live viewport — 20 assertions covering that each mode fills the axis it claims, that Full Page is maximal without overflowing, that a window resize re-fits, that the group is mutually exclusive, and that the magnifier leaves fit mode. Run it with ./test.sh --ui (plain ./test.sh keeps the 23 windowless tool checks). The screenshot above shows a 1600×1200 picture at Full Page — 44%, fully visible, no scrollbars. README and dist/Daub.app are rebuilt.

One judgement call worth flagging: I gave accelerators only to Actual Size (⌘1) and Full Page (⌘0). Full Height and Full Width have none, because the obvious candidates collide — ⌘W is already Stretch/Skew, and ⌘2 would be confusing next to the 2× item. Easy to add if you have keys in mind.

## Build environment

Tests are now real JUnit 5 tests, not main classes — otherwise mvn test would do nothing, which rather defeats the point of the conversion. The assertions are unchanged (the old expect(...) helpers now delegate to assertTrue), so the same ~110 checks run; they're just grouped into 13 test methods. UrlTest and StretchTest split naturally into independent methods; the sequential ones stayed whole.

The two-tier split survives as JUnit tags: window-opening tests carry @Tag("ui"), which surefire excludes unless -Pui is active. Surefire also sets java.awt.headless=false, since even the "no window" tests build Swing components. Screenshots now go to target/screenshots/ through a shared Screens helper rather than the working directory.

Three decisions worth your attention:

- build.sh and test.sh are gone. They'd have become one-line mvn wrappers. run.sh and package.sh stayed because they genuinely do more (dock name, icon generation, jpackage). If you want the old entry points back as wrappers, easy.
- Build output moved to target/, Maven-style — so the app bundle is now target/Daub.app, not dist/, and mvn clean wipes everything generated.
- JUnit 5 is the only dependency, test-scoped, pinned to 5.12.2 with plugin versions pinned too — all already in your ~/.m2, so the build works offline (mvn -o).

Also updated: --mac-package-identifier is now com.github.davidnewcomb.daub (was uk.co.bigsoft.daub), plus README, CLAUDE.md and a .gitignore. I verified the documented commands literally — including mvn test -Dtest='UrlTest#authentication' and the lint line — and confirmed the jar and the .app both launch cleanly.

### Windows Build

Yes — jpackage does MSI. The catch is that it can't cross-compile: an MSI must be built on Windows with the WiX Toolset installed. No code changes were needed; the app is pure Swing.

I've set up the Windows half:


The MSI registers a Start-menu entry, offers a desktop shortcut, and lets the user pick the install directory. It carries a fixed --win-upgrade-uuid, so later versions upgrade the installed copy instead of sitting beside it — that GUID shouldn't change. The script checks for jpackage and light.exe up front and explains what's missing rather than failing deep inside WiX.

Windows needs a .ico, which ImageIO can't write, so tools/MakeIcon now assembles one by hand: 16–128px as 32-bit DIBs, 256px as PNG. Same artwork, no new dependency.

Since you may not have a Windows box to hand, .github/workflows/installers.yml builds both installers on GitHub runners (on a v* tag or on demand) and uploads each as an artifact. package.sh is now package-macos.sh, to make the pair obvious.

What I verified, and what I couldn't. The macOS path still works end to end — full suite green, target/Daub.app rebuilt and launched. The .ico I checked properly: macOS file reads it as "MS Windows icon resource - 7 icons", every directory offset and DIB payload length is exact, channel order and alpha are right (transparent corner, opaque centre, both daub colours surviving the downscale), and the embedded 256px entry renders correctly.

But I have no Windows machine and no PowerShell here, so package-windows.ps1 has never been executed, and the workflow has never run. The YAML parses and the script is straightforward, but treat the first run as the real test. Two spots most likely to need a nudge: whether choco install wixtoolset lands WiX where my GITHUB_PATH line expects it, and whether mvn -B test is happy with Swing on a Windows runner — drop that step if not, it isn't needed for packaging.

One alternative I didn't take: there are third-party Maven plugins that wrap jpackage, which would fold this into mvn -Pwindows package instead of a separate script. I stuck with scripts to match the existing macOS one and avoid a dependency I can't exercise — say the word if you'd prefer it driven from the POM.

### Linux Build

It mirrors the Windows script: checks for jpackage and the packaging tools up front with distro-specific install hints, auto-detects deb vs rpm when you don't say, and registers Daub in the applications menu under Graphics via --linux-shortcut. Debian requires a maintainer address — it defaults to yours and can be overridden with $DAUB_MAINTAINER, which you may want to change if you ever hand packaging to someone else. A linux job building the .deb joins the CI workflow.

Two related fixes fell out of doing this:

A real bug for headless machines. Surefire was pinning java.awt.headless=false, and UrlTest.menu builds a JFrame. On a Linux CI runner that combination doesn't skip — isHeadless() reports false because we forced it, so AWT tries to reach an X server and dies with an AWTError. The headless flag is now a property, that test skips itself on GraphicsEnvironment.isHeadless(), and the Linux CI job passes -Dawt.headless=true. Verified: mvn test -Dawt.headless=true → 7 run, 1 skipped, green. That would have broken your first CI run on Linux.

The icon. Linux wants a PNG rather than .icns or .ico, so MakeIcon now sizes a PNG from its filename — daub-256.png emits 256px, icon-1024.png the full master. Confirmed both come out at the right dimensions.

What I could verify: the script parses under bash -n, the icon it generates is correct, the YAML parses, and the macOS path plus the full suite (13 tests with -Pui, 7 headless) still pass. What I could not: package-linux.sh has never been executed — no Linux here, same as the Windows script.

That last point is fixable, though. You have the Docker CLI installed but no daemon running. If you start Docker Desktop, I can run the script inside a ubuntu + Temurin container and build an actual .deb — turning both the script and the CI recipe from "reviewed" into "tested". Say the word and I'll do it.

