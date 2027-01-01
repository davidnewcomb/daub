# Daub

Microsoft Paint rewritten in Java with a few extra tweaks.

A bitmap painting program for the desktop in the spirit of the classic system paint
accessories: a tool box down the left, a colour box along the bottom, and a white
canvas you draw straight onto. Written in plain Java Swing — no dependencies, no
build system beyond `javac`.

![The Daub window](docs/screenshot.png)

## The name

To **daub** is to apply paint in rough, bold strokes. It's an ordinary English word for painting
without precision, which is a fair description of a 16-tool bitmap editor — and mildly
self-deprecating in a way that suits a paint accessory rather than a serious image editor.

## Running it

```bash
mvn package           # compile, test and build target/daub.jar
mvn test              # tool behaviour and URL handling, no windows
mvn test -Pui         # …plus windowed checks of the menus and dialogs
./run.sh              # builds if needed, then starts Daub
./run.sh picture.png  # …opening a file
./package-macos.sh    # builds target/Daub.app (via jpackage)
```

A Maven project (`com.github.davidnewcomb:daub`) needing a JDK 17 or newer — developed
against 21. JUnit 5 is the only dependency, and it is only used by the tests.

## Installers

`jpackage` bundles the application with a cut-down Java runtime, so whoever installs it does
not need Java. It cannot cross-compile, though: **each installer has to be built on the system
it targets.**

| Target | Build it with | Needs |
|---|---|---|
| `target/Daub.app` | `./package-macos.sh` | macOS |
| `target/Daub-1.0.0.msi` | `.\package-windows.ps1` | Windows, plus [WiX Toolset 3.14](https://github.com/wixtoolset/wix3/releases) on `PATH` |
| `target/Daub-1.0.0.exe` | `.\package-windows.ps1 -Type exe` | as above |
| `target/Daub/` (a folder with `Daub.exe`) | `.\package-windows.ps1 -Type app-image` | Windows only — no WiX |
| `target/daub_1.0.0-1_amd64.deb` | `./package-linux.sh deb` | Linux, plus `dpkg-deb` and `fakeroot` |
| `target/daub-1.0.0-1.x86_64.rpm` | `./package-linux.sh rpm` | Linux, plus `rpmbuild` |
| `target/Daub/` (a folder with `bin/Daub`) | `./package-linux.sh app-image` | Linux only — no packaging tools |

`./package-linux.sh` with no argument picks deb or rpm, whichever the system can build. Both
land Daub in the applications menu under Graphics. The Debian maintainer address comes from
`$DAUB_MAINTAINER` if you set one.

The MSI puts Daub in the Start menu, offers a desktop shortcut and lets the user choose the
install directory; `-PerUser` installs without needing an administrator. Later versions
upgrade the installed copy in place rather than sitting beside it, which is what the fixed
`--win-upgrade-uuid` in the script is for — do not change it.

If you have no Windows or Linux machine to hand, `.github/workflows/installers.yml` builds
all three on GitHub runners; it runs on a `v*` tag or on demand from the Actions tab, and
leaves each one as a downloadable artifact.

Nothing stops a Windows user running the plain jar either — `java -jar daub.jar` — if they
already have a JRE.

## The tool box

| | | |
|---|---|---|
| **Free-form select** | lasso a region | drag inside it to move, Ctrl-drag to copy |
| **Select** | rectangular marquee | eight handles resize it |
| **Eraser** | paints the background colour | right-drag replaces *only* the primary colour |
| **Fill** | flood fill | exact colour match |
| **Pick colour** | eyedropper | hands control back to the previous tool |
| **Magnifier** | 1× to 12× | right-click zooms back out |
| **Pencil** | one pixel wide | |
| **Brush** | round, square or calligraphic nib | size slider |
| **Airbrush** | keeps spraying while held | spread slider |
| **Text** | drag a box and type in place | font, size, bold and italic |
| **Line** | Shift snaps to 45° | |
| **Curve** | drag the line, then bend it twice | |
| **Rectangle / Rounded / Ellipse** | Shift gives a square or circle | |
| **Polygon** | click each corner, double-click to close | |

Shapes honour three fill modes: outline only, outline plus background fill, or a
solid fill in the drawing colour.

## Mouse and keyboard

* **Left button** draws with the primary colour, **right button** with the background colour — for every tool.
* **Shift** constrains shapes; **Ctrl-drag** copies a selection instead of moving it; **arrow keys** nudge it.
* **Ctrl/⌘-wheel** zooms; plain wheel scrolls.
* *View* sizes the picture: **Actual Size** (`⌘1`), **Full Page** (`⌘0`), **Full Height** and **Full Width**
  re-fit as the window changes, while 2×–12× are fixed magnifications. The status bar shows the current scale.
* Drag the handles on the canvas edge to resize the picture; drop an image file on the window to open it.
* *File ▸ Open URL…* (`⇧⌘O`) opens a picture from the web. Only `http` and `https` addresses are
  accepted, and `https` is assumed if you leave the scheme off. The address is pre-filled from the
  clipboard when it holds one, and the download runs in the background so a slow server cannot
  freeze the window. Saving such a picture asks where to put it.
* If the server asks for a login (HTTP Basic), Daub prompts for a user name and password, naming
  the server and its realm. You can also put them in the address — `http://user:password@host/pic.jpg`
  — in which case they are sent only to that host, never to a redirect target. Nothing is stored:
  a second picture from the same server asks again. Digest authentication is not supported.
* `⌘Z` / `⇧⌘Z` undo and redo (30 steps) · `⌘X` `⌘C` `⌘V` cut, copy, paste (via the system clipboard)
  · `⌘A` select all · `⌘K` crop to selection · `⌘E` attributes · `⌘R` flip and rotate
  · `⌘W` stretch and skew (*Aspect ratio*, on by default, drives both axes from one figure) · `⌘I` invert colours · **Esc** drops the selection or the shape in progress.

**Transparent mode** (the selection options, or *Image ▸ Draw Opaque*) makes the
background colour drop out when a selection or a text box is stamped down.

## How the code fits together

Standard Maven layout: the application lives in `src/main/java/com/github/davidnewcomb/daub/`,
its tests and dev utilities in `src/test/java/com/github/davidnewcomb/daub/`.

```
src/main/java/com/github/davidnewcomb/daub/
  Daub.java           main window: menus, file handling, wiring
  CanvasPanel.java    the drawing surface — bitmap, zoom, selection, text editing, input
  Tool.java           the tool interface; coordinates are always in image space
  ToolContext.java    what a tool is given: image, colours, modifiers, undo hook
  Tools.java          the roster shown in the tool box
  FreehandTools.java  pencil, brush, eraser, airbrush, fill, picker, magnifier
  ShapeTools.java     line, curve, rectangle, rounded rectangle, ellipse, polygon
  SelectionTools.java rectangular and lasso selection, move and resize
  TextTool.java       drags out a box; CanvasPanel hosts the in-place editor
  Selection.java      a region that can be lifted off the canvas and put back down
  History.java        snapshot undo/redo
  ImageOps.java       flip, rotate, scale, stretch/skew, invert, greyscale
  UrlImages.java      Open URL: address checking and the http/https download
  ToolPalette.java    tool box; OptionsPanel.java  per-tool options strip
  ColorPalette.java   active colour pair and swatches
  ToolIcons.java      every icon is drawn at run time — there are no image assets
  StatusBar.java      cursor position, selection or image size, zoom
  Dialogs.java        the Image menu dialogs

src/test/java/com/github/davidnewcomb/daub/
  SmokeTest.java      every tool, checked on the pixels it produces (no window)
  UrlTest.java        addresses, downloads, authentication (no window)
  FitTest.java        the View menu against a live viewport          [ui]
  StretchTest.java    the Stretch and skew dialog                    [ui]
  UrlUiTest.java      Open URL end to end, sign-in included          [ui]
  GuiShot.java        renders the window to a PNG; MenuDump prints a menu
```

Tests that open a window are tagged `ui` and skipped unless you ask for them. They render
what they check into `target/screenshots/`, which is also where `docs/screenshot.png`
comes from:

```bash
java -cp target/classes:target/test-classes com.github.davidnewcomb.daub.GuiShot docs/screenshot.png
```

Tools never touch the view directly: they get a `ToolContext`, draw into the
`BufferedImage` it hands them (or draw a preview in image space, which the canvas
scales for the current zoom), and call `snapshot()` once at the start of an edit so
undo has a restore point.
