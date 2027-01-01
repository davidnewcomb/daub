# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

Daub — a bitmap painting program in the spirit of the classic system paint accessories,
written in plain Java Swing. A Maven project (`com.github.davidnewcomb:daub`) on JDK 17+,
developed on 21; JUnit 5 is the only dependency and only the tests use it. `README.md` has
the user-facing feature list and a map of every source file; this file covers the parts that
only become clear after reading several of them.

## Commands

```bash
mvn package           # compile, test, build target/daub.jar
mvn test              # the tests that open no window
mvn test -Pui         # every test, windows and all
mvn test -Dtest=UrlTest#authentication      # one test, or one class
mvn test -Dawt.headless=true               # as a machine with no display would run it
./run.sh [file]       # package (skipping tests) and launch
./package-macos.sh    # target/Daub.app via jpackage, icon drawn by tools/MakeIcon
./package-linux.sh    # target/daub_1.0.0-1_amd64.deb (or rpm) — Linux only
.\package-windows.ps1 # target/Daub-1.0.0.msi — Windows only, needs WiX 3.14
```

Tests that open a window carry `@Tag("ui")`; surefire excludes that tag unless the `ui`
profile is active. Surefire sets `java.awt.headless=${awt.headless}`, false by default because
even the "no window" tests construct Swing components. On a machine with no display pass
`-Dawt.headless=true`: forcing it false there is worse than useless, since AWT then tries to
reach an X server and dies with an `AWTError` instead of letting `UrlTest.menu` skip itself on
`GraphicsEnvironment.isHeadless()`. That is why the Linux CI job passes it.

Lint the way CI would, ignoring the Swing noise:

```bash
javac -Xlint:all,-serial,-this-escape -d target/lint $(find src/main/java -name '*.java')
```

`tools/MakeIcon.java` sits outside the Maven source roots on purpose — it is build tooling,
not application or test code, and each packaging script compiles it on its own. It writes a
1024px PNG (which macOS turns into an `.icns`) or a multi-size Windows `.ico`, picked by the
extension of each output path; ImageIO has no ICO writer, so that file format is assembled by
hand — small sizes as 32-bit DIBs, the 256px entry as PNG.

**jpackage cannot cross-compile.** An MSI can only be built on Windows, a `.deb` or `.rpm`
only on Linux, a `.app` only on macOS — which is why there are three packaging scripts and why
`.github/workflows/installers.yml` builds each on its own runner. None of them is a
cross-platform build; do not try to merge them.

## Seeing the UI without a screen

There is no UI test framework here. Five patterns do the job, and new UI work should extend
them rather than invent a sixth:

* **`SmokeTest`** — constructs `CanvasPanel` and drives tools through `ToolContext`
  with no window at all (Swing components can be built headless; only `JFrame` needs a
  display), then asserts on `image.getRGB(...)` values. This is where tool behaviour is
  pinned down.
* **`FitTest`** — opens a real `Daub` frame, finds components by walking the
  container tree, and clicks actual `JMenuItem`s. Needed for anything that depends on a live
  viewport, layout or menu state.
* **`UrlUiTest`** — the pattern for a *modal* dialog: `invokeLater` the click that opens
  it (never `invokeAndWait`, which would deadlock on the nested event pump), then find the visible
  `JDialog` through `Window.getWindows()`, fill its field and click its button.
* **`StretchTest`** — a dialog whose fields change shape (`CardLayout` behind the
  Aspect ratio box). Both cards stay children of the panel, so a test must filter by
  `isShowing()` rather than counting every `JSpinner` it finds.
* **`GuiShot`** / **`MenuDump`** — not tests (their names deliberately miss surefire's patterns),
  but `main` classes beside them: paint the frame into a PNG (`frame.paint(image.getGraphics())`,
  no screen-capture permission required) or print a menu's structure. Run with
  `java -cp target/classes:target/test-classes com.github.davidnewcomb.daub.GuiShot out.png`.
  Use these to *look* at a change; `docs/screenshot.png` is regenerated with GuiShot.

Tests write what they render to `target/screenshots/` via the shared `Screens` helper — never
to the working directory.

## Architecture

### Tools never touch the view

`Tool` (press/drag/release, plus optional `paintPreview`, `commit`, `cancel`) is handed a
`ToolContext`, which is the only channel to the image, the colours, the modifier keys and the
undo hook. `CanvasPanel` dispatches mouse events to the active tool and nothing else. Adding a
tool means three edits: the class (in `FreehandTools`/`ShapeTools`/`SelectionTools` or its own
file), an entry in `Tools.ALL`, and a `case` in `ToolIcons.draw`; add a `case` in
`OptionsPanel.showOptionsFor` if it has settings.

Invariants a tool must honour:

* **Coordinates are always image pixels.** `paintPreview` receives a `Graphics2D` already scaled
  by the view, so previews are drawn in image space too.
* **Call `ctx.snapshot()` exactly once**, at the start of an editing gesture — not per drag event,
  or undo will rewind one mouse move at a time.
* **Respect the two-colour convention**: `drawColor()` is primary for the left button and
  background for the right; `fillColor()` is the opposite. This holds for every tool.
* **Shape tools write nothing into the image until release** — until then they only preview.
  Multi-click tools (Curve, Polygon) and the text box distinguish `commit` (rasterise what's
  there; called when the tool changes or before saving) from `cancel` (discard; Escape).

### CanvasPanel is the hub

It owns the `BufferedImage`, the scale and fit mode, the `Selection`, the `History`, and the
in-place text editor (a `JTextArea` added as a child, positioned in screen pixels). `Daub` is
only menus, file handling and wiring. Both `Daub` and `StatusBar` react to
`canvas.addChangeListener(Runnable)`; `Settings` has the same plain-`Runnable` listener idiom.

### Scale and fit

Scale is a **`double`**, not an integer zoom — fit modes have to shrink. Convert with the
private `toScreen(...)` and public `toImage(...)`; never integer-divide by the scale.
`Fit.{NONE,PAGE,WIDTH,HEIGHT}` is recomputed from the viewport (`refit()`) on window resize and
whenever the picture changes size, so it is a mode, not a stored number. Two things keep it
stable and must be preserved:

* `applyScale` ignores changes smaller than `0.0005`, which breaks the feedback loop where a
  new scrollbar shrinks the viewport, which re-fits, which moves the scrollbar…
* `CanvasPanel.VIEW_PADDING` must stay equal to the `FlowLayout` gap `Daub` uses around the
  canvas, or fit modes will be off by that margin.

Any fixed zoom (menu, magnifier, ⌘-wheel) resets `fit` to `NONE`.

### Selection lifecycle

A `Selection` starts as a marquee over untouched canvas pixels, becomes **floating** when
`lift()` grabs its pixels (filling the hole with the background colour, unless Ctrl-dragging to
copy), and is **stamped** back down by `commitSelection()`. Lifting drops the lasso mask — the
alpha in the grabbed pixels carries the shape from then on. Transparent mode keys the background
colour out at paint/stamp time rather than at lift time. Almost every operation that replaces or
saves the image calls `commitSelection()` and `commitText()` first; keep doing so.

### Smaller conventions

* Undo is whole-image snapshots, 30 deep (`History`). Cheap enough at these sizes; don't
  over-engineer it into a command pattern without a reason.
* Images are `TYPE_INT_ARGB` throughout (`ImageOps.TYPE`), and the canvas is kept effectively
  opaque — `ImageOps.flatten` is only for formats without alpha (jpg, bmp).
* Anti-aliasing is **off by default**, for crisp classic-paint edges. `ToolContext.applyHints`
  is the single place rendering hints are set; go through it.
* Every icon is drawn in code (`ToolIcons`, `tools/MakeIcon`). There are no image assets, and
  none should be added — deliberately, so nothing resembles another product's artwork.
* All network access lives in `UrlImages`, behind an `http`/`https` allow-list — `file:`, `jar:`,
  `data:` and the rest are refused by `parse`, and redirects use `Redirect.NORMAL` so they cannot
  downgrade to http or leave those two schemes. There is a body-size cap, and `fetch` must be
  called off the event thread (`Daub.download` wraps it in a `SwingWorker`). Keep new remote
  loading in that one place.
* HTTP Basic auth goes through `java.net.Authenticator` rather than an `Authorization` header we
  set ourselves, so credentials only ever reach the host that issued the challenge — a fixed
  header would be copied to redirect targets. `UrlImages.Credentials` keeps the prompt out of
  that class; `Daub.passwordPrompt` supplies it, caps retries at two, and hops to the event
  thread with `invokeAndWait` because it is called on the worker. Two HttpClient behaviours are
  worth knowing: it surfaces a giving-up authenticator as `IOException("No credentials provided")`
  (translated to a real message, or to `UrlImages.Cancelled` when the prompt was dismissed —
  which `Daub` swallows silently), and it only speaks Basic, so other schemes are reported by
  name from the `www-authenticate` header.
* **Plain `http` must stay on HTTP/1.1** (`UrlImages.httpVersion`). HttpClient's default is
  HTTP/2, which over plain http sends an h2c upgrade; servers that accept the upgrade header
  and then never answer leave the request hanging until it times out — a Node dev server did
  exactly that. `https` keeps HTTP/2, where ALPN settles it cleanly. `UrlTest.httpVersion`
  guards this with a raw socket server that reproduces the hang.
* `Daub.documentName` — not `file` — is what titles and prompts display, because a picture opened
  from a URL has no `File`. Opening one leaves `file` null so Save falls through to Save As.
* UI strings use British spelling ("Colours", "Greyscale", "colour"); match it in new menus,
  tooltips and dialogs.
