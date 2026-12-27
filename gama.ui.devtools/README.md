# GAMA Developer Tools (`gama.ui.devtools`)

An Eclipse plugin for the developers of GAMA. It adds a **GAMA** menu to the menu bar and a **GAMA** sub-menu to bundle projects, with **Add to GAMA build...**. GAML plugins also have **Clean...**, **Update headers...** and **Report missing annotations...**.

## Installation

Install it in the Eclipse IDE used to develop GAMA, not in GAMA itself. For GAMA development, use
**Eclipse IDE for Java and DSL Developers 2026-03 or newer**, with JDT, PDE and Xtext/MWE2. The GAMA
branch declares its required release in `gama.parent/pom.xml`. Eclipse must run on Java 21 or newer;
its bundled JustJ runtime is suitable. A separate **full JDK 25**
is needed for compiling and running GAMA; the guided setup below helps register it.

1. In Eclipse, choose *Help > Install New Software...*
2. Add the update site `https://gama-platform.org/gama.devtools/`.
3. Select **GAMA Developer Tools**, then restart Eclipse.

The feature requires [JAutodoc](https://jautodoc.sourceforge.net/), used for Javadoc and file headers.
The published composite update site includes JAutodoc's own site
(`https://mkesting.github.io/jautodoc-update/latest/`) as a child, so Eclipse can install it with the
tools when it is missing without relying on discovery of other update sites. Existing installations
get it with their next tools update.

If an older published site reports that `net.sf.jautodoc.feature.feature.group` is missing, add
`https://mkesting.github.io/jautodoc-update/latest/` under *Help > Install New Software...*, keep
*Contact all update sites during install to find required software* checked, then retry installing
**GAMA Developer Tools**.

At each startup, the workspace is brought in line with the GAMA JAutodoc settings
(`utils/JAutodoc Preferences for Gama.epf`), so changes to that file reach existing workspaces with the next
tools update. Devtools remembers the values it wrote: a setting is only updated while it is at JAutodoc's
default or still holds that value, so settings customized in *Preferences > Java > JAutodoc* are kept.
Checking that file in **Install GAMA sources** overwrites them all. The settings add the GAMA file header (its `${gama_version}`
follows the version set in **Update Java headers...**), complete existing Javadoc without TODO markers,
skip private and overriding members, use the Eclipse comment formatter, derive getter/setter comments from
fields and expand common method prefixes (`get` → "Gets the", `is` → "Checks if", `compute` → "Computes
the"...). The GAMA cleanup profile runs JAutodoc's Javadoc and header cleanups with these settings.

Installing devtools does not install shared models or other GAMA extensions into Eclipse. The source
installers below offer those projects for development in the workspace.

**Recommended:** accept the startup prompt when the workspace has no `gama.core` project, or choose
**GAMA > Get started...**.
See [Getting started](#getting-started) for the guided and manual setup paths.

Use **GAMA > Update GAMA tools...** to check the developer tools update site and install the latest
update directly, without Eclipse's software selection wizard. It updates only the installed developer
tools feature, not the rest of Eclipse. If no update is available, a dialog says so. The check and
installation run as cancellable background jobs; network and installation errors are reported rather
than treated as "no update". Eclipse still handles trust/signature prompts and restarting after
installation; a license prompt is shown only for licenses not already accepted. Finish any other software
installation or update before using this command. Workspace launches and plugins copied into `dropins`
must first be installed as the feature from the update site to use this action.

Availability is also checked in the background at startup and every hour. When a newer version is
published, the menu changes to **Update GAMA tools... (update available)**, and the first GAMA tools command
invoked afterwards in the session asks whether to update now (the command continues either way). The
background checks themselves do not install anything or show dialogs; failures are recorded in Eclipse's
Error Log and retried at the next hourly check. Workspace launches and dropins-only installations are skipped.

The menu fetches a fresh composite release list, bypassing the mutable descriptor's HTTP cache, then
checks the newest published feature directly in its immutable release repository. This avoids
GitHub Pages' cached HTTPS metadata hiding a deployment that is already visible at the HTTP address.
The up-to-date dialog shows both installed and latest published versions. If a newer version is
published but p2 cannot offer it as an update, the command reports that discrepancy instead of
claiming the tools are current.

The update site is built from `gama.p2site.devtools`, which contains only `gama.feature.devtools`. The workflow `.github/workflows/publish-devtools.yaml` of [gama-platform/gama.devtools](https://github.com/gama-platform/gama.devtools) publishes it on every change of the developer tools on `main`. Eclipse supplies the JDT/PDE, EGit/JGit and Gson dependencies; dependency graph analysis uses only the JDK, with no embedded libraries. To try local changes without installing, launch a runtime Eclipse from the workspace.

Build it locally from the repository root with `mvn -DskipTests package` (JDK 21 or newer, Maven 3.9). It does
not need the GAMA sources: the update site is produced in `gama.p2site.devtools/target/repository`.

The public URL is a composite p2 repository. Each workflow run adds an immutable child at
`releases/<run-id>-<attempt>/`; previous builds are retained on the `devtools-site` branch and included
in subsequent Pages deployments. Eclipse can therefore finish an installation using cached metadata even
after a newer build is published. Do not delete that branch or prune old releases while clients may need them.
Publishing requires permission for the workflow token to push to that branch; branch rules must allow it.

Local `target/repository` builds remain standalone repositories and are replaced by `clean`. For repeated
local installation, use a uniquely named ZIP for each build rather than a cached directory URL.

## Commands

The **GAMA toolbar** starts with the GAMA logo, which opens the same commands as the main GAMA menu.
It then provides blue icons for cleaning all GAMA plugins, running the UI,
debugging the UI, exporting a local release, and searching for a GAML keyword.
Run and Debug use the same GUI launch configuration as the menu commands. When no configuration
is associated yet, they open **Configure GAMA Launches** before launching; canceling does not launch.
Before each launch, the associated configuration is completed from its product (`gama.product` or
`gama.headless.product`): missing product features (feature-based launches), or missing plug-ins listed by
the product features for the current platform (plug-in-based launches, which then also include required
plug-ins automatically), and missing startup bundles are added and saved. Additions are reported in the
Error Log. Configurations launching all workspace and target plug-ins are left unchanged.
Every GAMA Developer Tools launch command refreshes the whole workspace recursively from disk before
starting the configured UI, headless or test launch. The refresh runs as a cancellable job with an Eclipse
progress dialog; canceling it prevents the launch. Eclipse then handles the launch normally. The progress
dialog respects Eclipse's preference to run operations in the background. The icons include
high-resolution variants for HiDPI displays.

When a GAMA UI Eclipse Application process terminates with exit status **42**, a dialog proposes
**Clean and Relaunch**, **Clean Only** or **Ignore**, once per launch. This status is reserved by
`gama.api.additions.GamaBundleLoader.EXIT_GAML_INITIALIZATION_FAILED` in
[gama-platform/gama](https://github.com/gama-platform/gama)
for fatal mandatory GAML API/core initialization failures. The value is mirrored here as a
cross-repository contract; the developer tools build does not depend on any GAMA runtime bundle.
Optional plugin failures, normal termination and other exit statuses do not trigger recovery.
GAMA also uses 42 for mandatory-additions failures in headless mode; those launches are deliberately
not monitored here.
There is no console fallback: older GAMA versions without this exit contract are not detected.

Detection covers PDE Eclipse Application launches using product `gama.ui.application.product` or
the direct applications `gama.export.DocumentApplication` (the current UI router) and
`gama.ui.application.GamaApplication`. It includes mapped/custom configurations using these identities
and Eclipse's own Run/Debug actions, not only the GAMA menu/toolbar. Explicit `-application` and
`-product` program arguments are considered, with an explicit application taking precedence over a
product as in Eclipse; configuration names and mappings alone are not evidence
of a GAMA UI launch. Headless/test launches and unrelated Eclipse applications are excluded.
Custom product IDs and launch types outside this coverage, and configurations relying solely on an
implicit target-platform application default, are not detected.

Recovery prompts to save modified editors, waits up to 10 seconds for any remaining part of the failed launch to stop,
then runs the existing **Clean GAMA plugins** workspace clean/rebuild. **Clean and Relaunch** starts
the same configuration in the original mode (run or debug) only after a successful rebuild regenerated
every `GamlAdditions` and left no build errors. Save/build cancellation, termination/build errors,
a removed configuration or workbench shutdown prevent relaunch. Errors are reported; no UI is
scheduled after the workbench closes.

The **GAMA** menu contains, without headings or icons: **Get started...** and a separator; the **Run GAMA** submenu
(Configure..., followed by a separator, Run UI / Run headless / Run tests, a separator,
Debug UI / Debug headless, a separator, Configure profiling... / Profile GUI / Profile Headless, then a separator,
Configure GAMA build... and Build local release...);
**Clean GAMA plugins**; **Repair GAMA plugins**; a separator; **Check workspace...** and
**Search GAML keyword...** directly in the menu and the **Report** submenu
(Native library dependencies / Missing annotations);
a separator; **Import GAMA project into plugin...** and **Create GAMA artefacts**; a separator; **Report an issue...**;
then **Install GAMA sources** and **Update GAMA tools...**.
The **Create GAMA artefacts** submenu lists all six creation wizards. They are also available in
*File > New > Other... > GAMA Development*.

| Command | What it does |
|---|---|
| **Get started...** | Step-by-step setup of a GAMA development environment: checks Eclipse and the JDK, installs and builds the sources, then runs GAMA (see below). |
| **Check workspace...** | Checks open GAMA plugin configuration, workspace projects and target-platform bundles required by the GUI product, and whether Eclipse has a compatible JDK 25. Offers to repair fixable plugin settings or open the core source installer; it does not change anything without confirmation. |
| **Search GAML keyword...** (`Ctrl/Cmd+Shift+Alt+K`) | Finds the Java code behind a GAML keyword (see below). |
| **Run GAMA > Run UI / Run headless / Run tests / Debug UI / Debug headless** | Refreshes the workspace recursively, then launches workspace GAMA through editable PDE Eclipse Application configurations. |
| **Run GAMA > Configure...** | Associates each flavor with an existing configuration or generates a default; provides editing and confirmed restoration of defaults. |
| **Run GAMA > Configure profiling...** | Installs or removes a `-XX:StartFlightRecording` argument in a GAMA launch configuration, without touching the other VM arguments. Offers popular presets (default recording, profiling, timed 60 s record, dump on exit) plus custom options, and shows the recording currently installed in the selected configuration. The recording filename is chosen automatically. |
| **Run GAMA > Profile GUI / Profile Headless** | Applies the JFR settings from **Configure profiling...** to the GUI (resp. headless) launch configuration, launches GAMA, then removes those settings again. The recording is written to `GAMA Profiling/GAMA-JFR-<GUI\|HEADLESS>-<date>-<time>.jfr` in the workspace, and that folder is opened in the operating system once GAMA has terminated. |
| **Clean GAMA plugins** (`Cmd+B` on macOS, `Ctrl+B` on Windows/Linux) | Saves the editors, refreshes the whole workspace recursively from disk, rebuilds `gama.annotations` and `gama.processor` and exports `gama.processor/gama.processor.jar`, and automatically repairs the plugins configuration (see *Configuration checks*). Disables the annotation processor, deletes the `gaml/` folders, touches `.factorypath` to invalidate cached processor classloaders and re-enables the processor. Factory-path contents and other processor entries are preserved. These steps only affect the GAMA plugins. Then runs a clean build and a full build of the whole workspace, and checks that every `GamlAdditions.java` was regenerated. The configuration is checked again afterwards: remaining problems appear in the Problems view, with quick fixes (`Ctrl/Cmd+1`). A cancellable Eclipse progress dialog appears unless background operation is preferred; it closes when the job finishes. Problems are reported, but there is no success summary. |
| **Automatic branch-change rebuild** | While Eclipse is open, checks the Git branch of repositories containing open GAMA plugins. After a branch switch settles, automatically refreshes, cleans and rebuilds the workspace using the same GAMA plugin reset as **Clean GAMA plugins**. The initial check does not trigger a build. |
| **Clean...** (context menu) | The same, limited to the GAMA plugins in the selection: only they are reset, cleaned and rebuilt. The initial refresh still covers the whole workspace. |
| **Run GAMA > Build local release...** | Builds a runnable GAMA folder for the current OS and architecture, using a privately managed Maven and including JDK 25. Choose the source checkout, JDK and destination (see below). |
| **Run GAMA > Configure GAMA build...** | Chooses features and individual plugin entries for local releases. Choices are saved per checkout in workspace preferences and applied only to the private release snapshot; source files and workspace launches remain unchanged. Restore product defaults to discard the overrides. |
| **Add to GAMA build...** (bundle context menu) | Adds the selected bundle to the Maven reactor and ensures its feature is reachable from `gama.product/gama.product`. Bundles with an independent, self-contained Maven reactor (such as `gama.shared.models`) retain their parent POMs; import their containing feature project first. GAMA-parented plugins can reuse a feature or create a dedicated one. The command is disabled when the bundle and its feature are already integrated into Maven and the GUI product. |
| **Repair GAMA plugins > Rebuild annotation processor** | Saves modified editors and regenerates `gama.processor/gama.processor.jar` from `Generate Processor.jardesc`. After a successful export, automatically runs **Clean GAMA plugins**, including the workspace refresh, configuration repair, annotation-processing reset and workspace clean/full build. Use it after modifying `gama.processor` or `gama.annotations`. |
| **Repair GAMA plugins > Regenerate Xtext grammar** | Saves modified editors and runs the MWE2 workflow `gaml.compiler.gaml.GenerateGaml` from `gaml.grammar` to regenerate the GAML grammar artifacts. After the workflow exits successfully, automatically runs **Clean GAMA plugins**. A failed or terminated workflow does not trigger cleaning or rebuilding. The `gaml.grammar`, `gaml.compiler` and `gama.ui.editor` projects must be open. |
| **Repair GAMA plugins > Update file headers** | Sets the GAMA version and copyright end year, updates existing headers and adds missing ones, with a mandatory per-file preview and undo. |
| **Report > Missing annotations** | Builds a Markdown report from the warnings of the processor. It lists the undocumented GAML elements and the untested operators, per plugin. |
| **Repair GAMA plugins > Generate missing tests** | Writes `models/Tests/Untested Operators.gaml` in each selected plugin (or all of them). It contains one `test` stub per operator reported as not tested, with its Java signature. Stubs already in the file are kept. |
| **Report > Native library dependencies** | Runs `jdeps` on compiled bundles and libraries and produces an interactive HTML dependency explorer and DOT export. This needs a full JDK, but no graph library. See [Static GAMA Dependencies Analysis](README_DEPENDENCIES_GRAPH.md) for standalone use and DOT compatibility. |
| **Update GAMA tools...** | Checks for and directly installs developer tools updates, or reports that no update is available. |
| **Report an issue...** | Opens `https://github.com/gama-platform/gama.devtools/issues/new` in the external web browser. Review and submit the issue on GitHub (sign-in may be required); nothing is submitted automatically. |
| **Import GAMA project into plugin...** | Copies a GAMA project directory into a plugin's `models/` library, updates its project metadata and includes `models/` in the PDE bundle (see below). |
| **Create GAMA artefacts > New GAMA Plugin / Skill / Operator / Action / Type / GAML Test Model** | Creation wizards, also available in *File > New > Other... > GAMA Development*. |
| **Install GAMA sources > Install core plugins... / Install community plugins...** | Offers sources by category, checks out selected repositories, imports selected projects and optionally applies working sets and workspace preferences (see below). |

In **New GAMA Plugin**, the **Plugin id** is also the Eclipse project name. Use dot-separated ASCII
Java identifiers, preferably lowercase (for example, `gama.extension.my_plugin`). Hyphens, spaces,
empty segments, segments starting with digits, Java keywords, reserved literals and a lone `_`
are rejected. Non-ASCII names are rejected because the annotation processor derives its package
name from the URI-encoded project name. The final segment must be unique among workspace GAMA
plugins: it determines `gaml.additions.<segment>.GamlAdditions`. The wizard explains naming errors
and disables **Finish** until they are corrected; uppercase package names produce a non-blocking
convention warning.

### Packaging a model project in a plugin

Choose **GAMA > Import GAMA project into plugin...** and select the source project directory (containing
`.project`), an open GAMA plugin and one of `Data`, `Demos`, `Library`, `Recipes`, `Tutorials` or
`Tests`. The assistant copies the project to `models/<category>/<project name>/`, leaving the source
untouched. It updates the copy's GAMA/Xtext natures and builder and sets its project comment to the
bundle symbolic name. It also adds `models/` to `bin.includes` in the plugin's `build.properties`.
Existing destination projects are never overwritten. Git metadata is excluded; linked resources and
symbolic links must first be copied into the project as ordinary files. Include all datasets and GAML
imports needed by the models, and check paths that point outside the project.

For the equivalent manual procedure, copy the complete project under
`models/<category>/<project name>/`, preserving its `.project`, models and data. Its `.project` should
declare `org.eclipse.xtext.ui.shared.xtextNature`, `gama.workspace.nature` and the
`org.eclipse.xtext.ui.shared.xtextBuilder`; set its comment to the bundle symbolic name. Remove obsolete
GAMA classification natures; the category is determined by the containing folder. Add `models/` to
`bin.includes` in `build.properties`. GAMA scans bundles declaring `gaml.extension` (as well as
`gama.core` and `gama.library`), so an arbitrary PDE bundle is not enough.

The plugin must also be included in the running product or installed as part of a compatible feature:
copying models alone does not distribute it. For a workspace launch, use **GAMA > Add to GAMA build...**
on the plugin if necessary, then launch GAMA and check the corresponding library category. To ship a
full application, include its feature in the product and build a release; for separate installation,
publish a feature and p2 update site for the target GAMA version. See
[Developing Plugins](https://github.com/gama-platform/gama/wiki/Developing-Plugins) and
[Creating a release of GAMA](https://github.com/gama-platform/gama/wiki/CreatingAReleaseOfGama).

The **Clean GAMA plugins** shortcut takes precedence over Eclipse's standard Build All binding in the default
key scheme. It always targets all GAMA plugins, regardless of selection. Explicit user bindings and more
specific editor bindings can still override it; configure these in *Preferences > General > Keys*.

Before refreshing and cleaning, the tools remove Eclipse project registrations whose directory or
`.project` file no longer exists on disk. Only workspace references are removed, never project files;
a notification lists the removed references. This also applies to the installation wizard's final build.

The recursive disk refresh is independent of which projects or folders are expanded in an Explorer.
After cleaning/building or the pre-launch refresh, the tools also explicitly refresh already-open
Project and Package Explorers, including expanded branches, without collapsing them or opening new views.
Workspace-wide cleaning discovers the GAMA plugins after refreshing their metadata from disk.

Both workspace-wide and selection-only cleaning set the workspace Java compiler compliance,
source level and generated bytecode target to **Java 25**, preserving unrelated compiler options.
These defaults apply to projects that inherit workspace settings; explicit project-specific compiler
settings are not overwritten. This does not change the workspace's default JRE or install a JDK.

After switching branches, use **Clean GAMA plugins** to rebuild `gama.processor.jar` and regenerate additions from the current sources.
Disabling/re-enabling annotation processing alone does not unload Eclipse's cached processor classes:
their static registration and import caches can retain classes deleted on the new branch and write
stale references back into a newly generated `GamlAdditions.java`. Touching `.factorypath` makes
JDT APT discard those classloaders at the next build's `PRE_BUILD` event, before regeneration.

## Getting started

### Recommended: guided setup

**GAMA > Get started...** guides new developers, or anyone using a new Eclipse installation or workspace,
through five pages. Install the developer tools first as described above. Every page can be revisited,
and each check explains how to fix a problem, with links.

1. **Eclipse**: the running Eclipse version (2026-03 or newer), the checked-out branch's Eclipse requirement
   when known, the Java running Eclipse (21 or newer), JDT, PDE, Xtext/MWE2 and the maximum heap. An older
   Eclipse is reported as an error; a newer release than the branch targets only produces a warning.
   Missing components link to *Install New Software...* for the running release; **Check again**
   repeats the checks. Install or update missing software yourself and restart Eclipse when required,
   then reopen the wizard. It does not install Eclipse components or change `eclipse.ini` automatically.
2. **JDK 25**: lists the registered JDK 25 installations and those found in the usual locations
   (`JavaVirtualMachines`, Homebrew, SDKMAN!, `~/.jdks`, asdf, `/usr/lib/jvm`, `Program Files`,
   `JAVA_HOME`...), or lets you choose a folder. A download link is given when none is found. Going to the
   next page registers the selected JDK. Two options, selected by default, make it the workspace default
   JRE and associate it with the JavaSE-25 and JavaSE-21 execution environments. Eclipse keeps running
   on its own Java runtime. Downloading and installing the JDK itself remain manual.
3. **Sources**: opens the core and community installers (see below), without starting
   a build. The page is complete when every project required by the GUI launch exists and is open.
4. **Build**: click **Clean and build now** to save the editors, refresh the workspace, repair plugin
   settings, regenerate the GAML additions, and clean and rebuild. The results include build errors,
   plugin configuration problems and unresolved target-platform requirements.
5. **Run GAMA**: uses the associated GUI launch configuration, or generates one from `gama.product`
   with the chosen registered JDK 25. Choose Run, Debug or configuration only, then Finish. Generating a
   new default keeps the old configuration. Run/Debug refreshes the workspace before launching.

The wizard is interactive, not an unattended installer: source selection and settings stay under your
control, and each action must be started explicitly. Its source installers do not schedule their own final
build, although Eclipse's normal automatic building can still occur during import. The **Build** page
requires a completed build attempt, not a successful build, and the Eclipse checks are advisory; resolve
reported problems before relying on a launch. Launch validation and PDE dependency checks still apply.

The normal target platform is the running Eclipse installation; no GAMA `.target` file needs to be
imported. The wizard reports unresolved dependencies and links to *Install New Software...* and
*Preferences > Plug-in Development > Target Platform*. It neither installs those dependencies nor
creates or activates a target definition.

At Eclipse startup, a workspace **without a `gama.core` project** prompts to open the wizard, unless
the workspace preference is disabled. A closed `gama.core` project also suppresses the prompt.
Declining without selecting **Do not ask again in this workspace** allows the prompt at the next startup.
The preference below turns it back on; **GAMA > Get started...** remains available regardless.

### Alternative: manual setup

The same setup can be performed without the guided wizard:

1. Install Eclipse IDE for Java and DSL Developers 2026-03 or newer, matching the GAMA branch's
   required release when possible, and PDE. Check that JDT and
   Xtext/MWE2 are available, Eclipse runs on Java 21 or newer, and `eclipse.ini` sets at least
   `-Xmx2048m` after `-vmargs`. Install these developer tools and restart Eclipse.
2. Install a full JDK 25. Add it under *Preferences > Java > Installed JREs*, select it as the default,
   and associate it with JavaSE-25 and JavaSE-21 under *Java > Installed JREs > Execution Environments*.
3. Use **GAMA > Install GAMA sources > Install core plugins...**, or clone
   `https://github.com/gama-platform/gama.git` (`main`) yourself and import its existing Eclipse projects
   in place. Include the product, features, required plugins, annotations, processor and grammar projects.
   Keep `gama.parent` imported but closed to avoid its Maven builder. The source installer can apply
   working sets and optional workspace preferences; it schedules a final build when used independently.
   The core installer also offers shared models, the graphical editor and Copilot. These additional
   repositories and community plugins are optional.
4. Use the running Eclipse as the target platform and install missing dependencies. Run
   **GAMA > Clean GAMA plugins**, then **GAMA > Check workspace...** and resolve remaining Problems.
5. Use **GAMA > Run GAMA > Configure...** to associate an existing GUI Eclipse Application configuration,
   or generate a default with JDK 25. Start **GAMA > Run GAMA > Run UI** or **Debug UI**.

For detailed source/build and contribution instructions, see
[GAMA's developer wiki](https://github.com/gama-platform/gama/wiki/developingGAMA).

## Building a local GAMA release

Choose **GAMA > Run GAMA > Build local release...**. The source checkout is determined automatically
from the workspace's `gama.parent` project, which must be imported; there is no source selector.
If Eclipse is older than the branch requires, the build stops before Maven starts. A newer Eclipse
only triggers a warning; Maven uses the Eclipse repository declared by the branch's POM.
The native destination chooser opens directly, with the release explanation as its prompt.
Choose an existing destination directory **outside** that checkout; canceling does not start a build.
Features explicitly included in the saved `gama.product/gama.product` are preserved.
The destination chooser remembers the previous destination. Eclipse prompts to save modified editors before starting. The build uses
the saved files on disk, including local source changes; it does not fetch, switch branches, modify
the checkout, or run the checkout's platform-wide packaging scripts.

The build automatically uses Eclipse's Java runtime when it is a **full JDK 25** matching the current environment.
Otherwise it uses the first compatible JDK 25 in Eclipse's *Installed JREs*.
If none is available, an error directs you to configure one there.
A JRE or Java 21 is sufficient for running the developer tools,
but cannot compile GAMA. Only the current Eclipse OS/architecture is built: macOS Intel/Apple Silicon,
Windows x86-64, or Linux x86-64. Unsupported environments are reported instead of falling back to
another platform.

No system Maven, shell, archive utility, or additional graph/build library is required. Apache Maven
3.9.16 is downloaded from Maven Central on first use, verified against its pinned SHA-512 checksum,
and cached in the plugin's workspace state. Maven's normal local dependency cache is reused. Internet
access is required for the initial download and any uncached Maven/p2 dependencies. The extension's
`org.eclipse.ui.console` dependency is declared explicitly and resolved by the normal Tycho build.

The background job snapshots the checkout sources into plugin state (excluding `.git`, `.metadata`, `target`
and `bin`), then stages any Maven reactor modules registered in `gama.parent/pom.xml` but located outside
the checkout into that private snapshot. Those external modules are built from the staged copies, not from
their original workspace locations. OS metadata such as `.DS_Store` and `Thumbs.db` is omitted from source,
product and bundled JDK copies. The job then installs `gama.annotations`, `gama.processor`, and finally
`gama.parent`, following GAMA's build order. Only Maven modules in the parent reactor and bundles in features
reachable from the GUI product are included. Use **Add to GAMA build...** on a workspace plugin to add those
Maven, feature and product links. The snapshot's target environments and product packaging tasks are restricted to
the current platform. Tests, signing, deployment and Maven build-cache restoration are disabled.
By default, the release builder uses the saved Maven reactor, repositories and product definition.
**GAMA > Run GAMA > Configure GAMA build...** lets you select features from that reactor (including external
source reactors), and uncheck individual plugins within source features. Checking or unchecking a feature
also checks or unchecks its nested features. Features supplied by the target platform can be selected,
but their plugin contents cannot be edited. The dialog saves checkout-specific overrides in workspace
preferences; only the private snapshot's product and feature definitions are changed. **Restore product
defaults**, then **Save configuration**, removes those overrides. Cancel leaves saved choices unchanged.
Maven modules are retained for dependency resolution. Required dependencies may still be resolved by
Tycho, and removing required contents can cause a build failure. If source changes invalidate saved
choices, the build reports them and asks you to restore the defaults.
Use **Add to GAMA build...** or the source installer's build-inclusion option below to make additional
source features available. Installing an extension in the running IDE alone does not add it to a release.
This builds the checkout's existing version; it does not bump versions or generate official installers.
Maven runs with `-T 2C` (two reactor workers per CPU core), building independent modules
in parallel while respecting dependencies. The annotations, processor and parent stages remain sequential.

After a successful **Rebuild annotation processor**, the tools record SHA-256 fingerprints of the
annotation/processor inputs and exported JAR in workspace plugin state. Local releases reuse its
compiled classes only when both fingerprints match the saved snapshot. Maven/Tycho still packages
and installs the two bundles, preserving its required artifact metadata, but skips their compilation.
Unverified exports or changed inputs use the normal compilation path. This does not enable
incremental compilation for the other GAMA bundles.
macOS `.DS_Store` files are excluded from processor exports and input fingerprints, preventing
duplicate Finder metadata entries without suppressing genuine export warnings.

Follow the **GAMA Local Release** Console and Eclipse's Progress view; cancellation terminates the
running Maven process and its subprocesses. A complete log is retained in plugin state, including on
failure. The first build can take considerable time and disk space: it needs room for a source
snapshot, Maven dependencies, product build outputs, and the final product with a copied JDK.
Temporary snapshots and incomplete destination folders are removed when the job finishes.
Cleanup retries if files appear during deletion (for example macOS Finder metadata).
If temporary files still cannot be removed, their path is recorded in Eclipse's Error Log;
this warning does not turn an already produced release into a failed build.

On success, `Gama.app` is placed directly in the chosen destination on macOS.
On Windows and Linux, a `Gama` folder is placed there, containing the launcher
(`Gama.exe` on Windows, `Gama` on Linux) and the selected JDK.
The success dialog says "GAMA produced in [folder path]" and offers **Close** / **Run**,
from left to right, with **Run** selected by default.
Build and launch logs are saved as `build.log` and `launch.log` inside `Gama.app/Contents`
on macOS, or inside the `Gama` folder on Windows/Linux. On macOS the app is opened through
Launch Services and system security prompts still apply.
Existing releases are never overwritten: move an existing `Gama.app` or `Gama` folder away,
or choose another destination before building. The launcher and supplied
headless scripts use the bundled JDK, so the folder is independent of Eclipse and the original JDK
installation. Keep the whole folder when moving it. This is an unsigned local build, not a signed
or notarized release; macOS security prompts may require explicitly allowing the app.

## Installing source projects

The **Install GAMA sources** submenu and the **Get started...** wizard offer just two installers:
**Install core plugins...** and **Install community plugins...**. Both group their choices using the
GAMA category names in `categories.xml`, independently of the Eclipse workspace working sets.

**Core plugins** opens directly on the project list for all four repositories below. Existing checkouts
are read as-is, without fetching or switching branches; missing repositories are cloned before the
list is loaded, even if none of their projects are selected. Already imported projects are grayed out
and cannot be checked. Only recommended base GAMA projects are preselected initially.
Choose **Advanced...** to open the repository settings, adjust branches or checkout directories, or
choose repositories or an entire category. **Next** applies those choices and returns to
the project list. All four repositories are checked initially:

| Category | Repository | Default branch |
|---|---|---|
| Core components | `https://github.com/gama-platform/gama.git` | `main` |
| Model library | `https://github.com/gama-platform/gama.shared.models.git` | `main` |
| Visualisation | `https://github.com/gama-platform-plugins/gama.graphical.modeling.git` | `GAMA_2026-06` |
| AI, LLMs, ML | `https://github.com/gama-platform/gama.copilot.git` | `main` |

For the base GAMA checkout, the project page preselects modules listed in `gama.parent/pom.xml` plus
`gama.parent`, including the export projects. `gama.processor`, `gama.annotations` and `gaml.grammar`
are required when that checkout is selected. Projects from additional repositories, including their
feature/build projects, are initially unchecked; already imported projects cannot be selected.
The Copilot repository contains GAMA's integration sources, not Microsoft's implementation.

**Community plugins** discovers repositories in `https://github.com/gama-platform-plugins` and lists
their Eclipse projects on `GAMA_2026-06`, including nested projects. Its category groups come from
`gama.category` in each project's POM, inheriting enclosing POM categories when absent; projects without
category metadata appear under **Others**. Load the list, then select projects or categories explicitly.
Only repositories containing selected projects are checked out. Repositories without the requested
branch or Eclipse projects are listed as unavailable, not silently switched to another branch.

The checkout parent directory is shared, with a separate subdirectory per repository by default.
An existing base GAMA checkout is reused when it is under that parent. Select a repository or project
row to edit and apply its HTTPS URL, branch and checkout directory. Selected repositories must have
separate, non-nested directories. Changing the community branch requires reloading its catalog.
Discovery uses GitHub's public API (with pagination); rate-limit and network errors are reported.
Clone/fetch uses JGit, so a separate Git executable is not needed. Public HTTPS repositories work
without authentication.

On the repository settings page, **Next** clones a missing repository or fetches, checks out the selected
branch and fast-forwards an existing clean checkout with a matching origin. If local changes exist,
you can abort or explicitly authorize
stashing them; unfinished Git operations and branches with local commits must be reconciled manually
or installed in another directory. It never resets or overwrites local edits. Checkout happens before
project selection and is retained on cancellation.
Projects are imported in place and shared with EGit, not copied into the workspace. Already imported
projects are grayed out and cannot be checked, and duplicate project names across repositories must be
resolved by selecting only one.

The final page offers additive working sets based on `utils/Project sets for Gama.psf`. Choose which sets
to create/update. Core installation preselects the **==================== EXPORT** working set, containing
the three export projects, alongside the other core working sets. Existing members are preserved and missing
projects are ignored. Selected community projects
that exist in the workspace are added to **==================== COMMUNITY**; it is populated dynamically rather
than maintained as an obsolete fixed experimental-project list. An option displays working sets as roots in
both Project Explorer and Package Explorer.
Shared-model bundles `gama.shared.models` and `gama.ui.shared.models` are added to the existing
**==================== MODELS** working set, alongside `gama.library`. Copilot projects are added to
**==================== EXTENSIONS**, not COMMUNITY; the graphical editor uses the existing
**==================== GRAPHICAL MODELLING** working set. The core installer preselects these existing
working sets, without renaming them. Feature and update-site projects are not members of MODELS.

Both installers offer **Include additional imported source features in GAMA launches and
Maven/release builds**, unchecked by default and disabled when only base GAMA is selected. This applies
only to the additional repositories, never the base GAMA checkout. It adds imported feature IDs to the GUI product
and to the mapped feature-based GUI launch, and registers the source build in the GAMA reactor.
An independent repository with a root POM is included as an aggregator: all its Maven modules are built
with their existing parents and settings, rather than rewriting them to inherit from GAMA.
Its HTTPS p2 repositories are also added to the GAMA parent for product dependency resolution;
repository URLs may reference properties declared in that source root POM.
Repositories without a root POM register their imported Maven projects individually.
Already imported projects from the same checkout can be included by reopening the installer with
no new projects selected. A mapped plug-in-based launch must first be replaced by a feature-based
configuration under **GAMA > Run GAMA > Configure...**.

The option does not install third-party bundles into Eclipse: resolve the optional features' dependencies
in the target platform before launching. For plug-ins without a feature, use **GAMA > Add to GAMA build...**
on the project instead. Normal GAMA users can install Copilot from GAMA's Support menu without checking
out sources or changing the default GAMA build.

Preference import is **opt-in**, with separate checkboxes for `Eclipse Preferences for Gama.epf`,
`Cleanup rules for Gama.xml`, `Code formatter rules for Gama.xml` and `JAutodoc Preferences for Gama.epf`. The named GAMA profiles are installed
and selected, preserving other profiles. The Eclipse export also contains cleanup/formatter settings and
**Java compiler defaults**; review that choice before importing it. Project-specific settings take
precedence. Importing preferences does not rewrite, clean up or format source files.

Closing **gama.parent** to disable its Maven compilation is recommended and selected by default. Finish saves
editors, imports projects, applies the chosen settings and, when opened independently from **Install GAMA
sources**, schedules a recursive workspace refresh followed by a clean and full workspace build.
When opened from **Get started...**, the explicit **Build** step handles that final build instead.
Neither source-installation path installs a JDK or resolves missing target-platform dependencies automatically.
Cancellation/failure retains completed checkouts/imports and reports the failure; there is no destructive rollback.

Explorer layout changes and JDT profile import are isolated in `install/WorkspaceSetup.java`. Eclipse does
not expose public APIs for all of these operations, so that adapter uses JDT's internal profile/Package
Explorer APIs and must be checked when updating the supported Eclipse platform.

## Running and debugging workspace GAMA

The run and debug commands in **GAMA > Run GAMA** share three launch configurations. **GUI** opens GAMA,
**Headless...** asks for mode/arguments (for example, an XML experiment file and output directory, or
`-batch experimentName "/path/model.gaml"`), and **Tests** generates a headless configuration with `-test`.
Headless arguments are remembered; tests report to Eclipse's Console.

On first use, select an existing **Eclipse Application** configuration or generate a default with a registered
**JDK 25**. An exact Java 25 JDK is required because the current product VM arguments enable preview features;
Eclipse itself can still run on Java 21. Add the JDK in *Preferences > Java > Installed JREs*.

Before Run/Debug, the tools check the product's GAMA feature and plugin projects, including nested
features. Missing or closed projects open **Install core plugins...** directly instead of attempting
the launch. Finish the installation and its background build, then run again. Generating a launch
configuration also offers this installation path when required projects are missing.

Default configurations, named `GAMA - GUI`, `GAMA - Headless` and `GAMA - Tests`, read the workspace
`gama.product/gama.product` or `gama.product/gama.headless.product`. Import the product project, the feature
projects listed by the product, and their GAMA plugins, and resolve the GAMA target platform. Creation checks
the required projects; PDE validates bundle dependencies at launch. No GAMA binaries are bundled in devtools.
Generated defaults use feature-based plugin selection, the product's common and OS-specific VM/program
arguments, startup levels, and configuration properties. `${build.id}` becomes `development` for these
workspace launches. GUI launches preserve the product's `-data @noDefault`, allowing GAMA to select
and initialize its workspace normally rather than forcing an uninitialized PDE runtime directory.
Headless and test launches replace the product's `-data` argument with separate runtime workspaces,
located beside the development workspace (`gama-runtime-headless`, `gama-runtime-tests`).
Generated launches clear the configuration area before launching, but do not clear runtime workspaces.

**Run GAMA > Configure...** lets you select each flavor and change its associated configuration. **Edit
configuration...** opens Eclipse's standard launch properties, including JRE, memory, arguments and plugins.
Existing configurations and customizations are never automatically rewritten. **Restore generated defaults...**
asks for confirmation, then creates and selects a fresh configuration; the old configuration is retained.
New product settings are picked up when generating defaults, not silently applied to existing configurations.
For GUI configurations generated before the workspace-selection fix, use **Restore generated defaults...**
once to create and select a corrected configuration, or add `-data @noDefault` to the existing program arguments.
These launch commands require the Eclipse Debug, Java launching and PDE launching bundles, installed as
devtools dependencies. They use public Eclipse APIs rather than version-specific PDE implementation classes.

## Updating Java headers

**GAMA > Update file headers** asks for a GAMA version and copyright end year. By default it processes all open GAMA plugins; the scope can be restricted to the selected GAMA projects. The next page previews the changes and lets you exclude individual files before applying them.

Every Java compilation unit in the projects' Java source folders is considered, including `package-info.java` and files created without a GAMA wizard. Missing GAMA headers are added, and existing ones have their filename, plugin name, version and GAMA copyright year updated. Existing copyright holders, author annotations and other license notices are preserved; a new GAMA header is prepended rather than replacing an unrelated notice. Files outside Java source folders (such as vendored files under `libs/`), generated `gaml/` sources, and derived resources are excluded.

Line endings, encoding and the rest of the file are preserved. Changes use Eclipse's refactoring preview and undo support, including its handling of open editor buffers and save state. The command is independent of Clean & Rebuild and never runs automatically. After applying it, the version and year are remembered and used by the Java wizards as well. This command does not change files in closed or non-GAMA projects.

## Finding the Java implementation of a GAML keyword

**GAMA > Search GAML keyword...** opens a dialog like *Open Type*. It lists the GAML keywords declared in the Java sources of the open projects, with the Java element that implements each one:

- operators, statements, skills, species, types, file, experiment and display types, classes and constants;
- actions and their arguments;
- attributes, with their getters and setters;
- facets.

The names are read from the annotations (`@operator`, `@symbol`, `@variable`, `@facet`, `@arg`...). Names given as constants, such as `IKeyword.SPEED` or a local `VELOCITY`, are resolved to their GAML value.

- The pattern matches the start of the names and is case-insensitive. `*` and `?` are wildcards when the pattern also contains a letter (`*_path`); on their own they find the operators `*`, `?`...
- To restrict the search to one kind, prefix the pattern with the kind: `facet:speed`, `op:+`, `action:go`, `attr:location`, `statement:draw`.
- The dialog opens with the selected text or the word under the caret, in any editor, including the GAML editor. For example, put the caret on `draw` in a model and press `Ctrl/Cmd+Shift+Alt+K`.
- Choosing one or several entries opens the Java files and selects the name in the annotation.

The index needs no build. The first search parses the annotated files (about one second for the whole GAMA code base), and each later search only parses the files that changed.

## Quick fixes on the processor warnings

The warnings of the annotation processor (`GAML: documentation missing for ...` and `GAML: operator '...' is not tested`) get quick fixes, in the Java editor and in the Problems view (`Ctrl/Cmd+1`). In the Problems view, a fix can be applied to all the selected warnings at once.

| Warning | Quick fixes |
|---|---|
| Documentation missing | **Add a @doc skeleton.** Adds `@doc("TODO: ...")` to the element, or fills its empty `@doc` or `doc = {}`. For attributes, arguments and facets, the documentation goes in the matching `@variable`, `@arg` or `@facet` annotation. The name can be a literal or a constant such as `IKeyword.SPEED`. |
| Operator not tested | **Add a @test skeleton.** Adds a deliberately failing `@test("false /* TODO ... */")` to replace with a real assertion. <br> **Mark as @no_test(Reason.ALREADY_TESTED)** or **@no_test(Reason.IMPOSSIBLE_TO_TEST)**. <br> **Generate a GAML test stub** in `models/Tests/Untested Operators.gaml`. |

The fixes only modify the Java sources. The warnings disappear at the next build.

## Configuration checks

Every clean and build repairs these problems before cleaning and reports the remaining ones afterwards. A GAMA plugin is a Java project whose `.factorypath` references `gama.processor`, or whose `plugin.xml` declares the `gaml.extension` extension point. The checker verifies the following.

**Annotation processing**
- APT is enabled.
- The generated source directory is `gaml`.
- Processing during reconcile is disabled.
- The factory path contains `/gama.processor/gama.processor.jar`.
- The processor jar exists and is not older than the processor sources.
- The generated additions exist.

**Build path and packaging**
- `gaml` is a source folder of `.classpath` and of `build.properties`.
- `plugin.xml` declares `gaml.extension`, and the bundle is a singleton.
- `models/` is exported.
- Library declarations are left unchanged: repairs never register JARs found under `libs/` automatically. Add runtime dependencies explicitly; attach source and Javadoc archives to their libraries instead of adding them to the runtime classpath.

**Naming and encoding**
- The encoding is UTF-8.
- The bundle name matches the project name.
- No two plugins share the same last segment. That segment names the generated package `gaml.additions.<shortcut>`.

## New GAMA plugin

The wizard creates a plugin with the following layout:

```
gama.extension.foo/
  src/<base package>/     Java sources (and an example operator)
  gaml/                   generated by the annotation processor (git-ignored)
  libs/                   third-party jars (optional)
  models/Tests/ ...       GAML models (Tests, Recipes, Library models, Data)
  META-INF/MANIFEST.MF  build.properties  plugin.xml  pom.xml  README.md
  .classpath  .factorypath  .settings/ (APT, JDT, encoding)
```

Choose a category by its display name from the bundled `categories.xml`. The wizard writes its id to
the plugin's `pom.xml` as a Maven property, for example:

```xml
<properties>
    <gama.category>gama.category.io</gama.category>
</properties>
```

This is build-time metadata only; no category extension or runtime manifest header is generated.
The `plugin.xml` still declares `gaml.extension`.

By default the project goes next to the other GAMA projects, in the git repository. The wizard can also do the following:
- register the module in `gama.parent/pom.xml`;
- add the plugin to `gama.feature.extensions`, or create a dedicated `gama.feature.extension.<shortcut>` feature and reference it in `gama.p2site/category.xml`.

A clean and rebuild of the new plugin is then started, using the same operation as **Clean GAMA plugins**.

## Preferences

*Preferences > GAMA Developer Tools*: the default vendor and plugin id prefix of the wizards, and whether
to offer the **Get started** wizard when the workspace contains no GAMA sources (stored per workspace).
