/*******************************************************************************************************
 *
 * LaunchGamaHandler.java, in gama.ui.devtools, is part of the source code of the GAMA modeling and simulation platform
 * (v.2025-03).
 *
 * (c) 2007-2026 UMI 209 UMMISCO IRD/SU & Partners (IRIT, MIAT, ESPACE-DEV, CTU)
 *
 * Visit https://github.com/gama-platform/gama for license information and contacts.
 *
 ********************************************************************************************************/
package gama.ui.devtools.handlers;

import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.core.runtime.jobs.JobChangeAdapter;
import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.ILaunch;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.debug.core.ILaunchManager;
import org.eclipse.debug.core.ILaunchesListener2;
import org.eclipse.debug.ui.DebugUITools;
import org.eclipse.jdt.launching.IJavaLaunchConfigurationConstants;
import org.eclipse.jface.dialogs.InputDialog;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.window.Window;
import org.eclipse.jface.wizard.WizardDialog;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.handlers.HandlerUtil;

import gama.ui.devtools.launch.GamaLaunchDialog;
import gama.ui.devtools.launch.GamaLaunches;
import gama.ui.devtools.launch.GamaLaunches.Flavor;
import gama.ui.devtools.launch.GamaStartupMonitor;
import gama.ui.devtools.launch.JfrProfiling;
import gama.ui.devtools.launch.JfrProfilingDialog;
import gama.ui.devtools.util.ResourceUtils;
import gama.ui.devtools.util.ExplorerRefresh;
import gama.ui.devtools.install.InstallModel.Kind;
import gama.ui.devtools.wizards.InstallSourcesWizard;

/** Run and Debug share the same configurations and use Eclipse's normal launch infrastructure. */
public final class LaunchGamaHandler extends AbstractHandler {

	@Override
	public Object execute(final ExecutionEvent event) {
		var window = HandlerUtil.getActiveWorkbenchWindow(event);
		if (window == null) { return null; }
		var shell = window.getShell();
		String requested = event.getParameter("gama.ui.devtools.launchFlavor");
		Flavor flavor = requested == null ? Flavor.GUI : Flavor.valueOf(requested);
		try {
			if ("configure".equals(event.getParameter("gama.ui.devtools.launchMode"))) {
				new GamaLaunchDialog(shell, flavor).open();
				return null;
			}
			Set<String> missing = GamaLaunches.missingProjects(flavor);
			if (!missing.isEmpty()) {
				new WizardDialog(shell, new InstallSourcesWizard(Kind.CORE, missing)).open();
				return null;
			}
			ILaunchConfiguration config = GamaLaunches.mapped(flavor);
			if (config == null) {
				GamaLaunchDialog dialog = new GamaLaunchDialog(shell, flavor);
				if (dialog.open() != Window.OK) { return null; }
				config = dialog.result();
				flavor = dialog.selectedFlavor();
			}
			config = GamaLaunches.ensureProductContents(config, flavor);
			GamaLaunches.validate(config, flavor);
			if (flavor == Flavor.HEADLESS) {
				String args = config.getAttribute(IJavaLaunchConfigurationConstants.ATTR_PROGRAM_ARGUMENTS, "");
				InputDialog input = new InputDialog(shell, "GAMA Headless Arguments",
						"Choose the headless mode and arguments, for example:\n"
								+ "\"/path/experiment.xml\" \"/path/output\"\n"
								+ "-batch experimentName \"/path/model.gaml\"\n"
								+ "-help, -validate, or -socket port\n\nThese arguments are saved in the configuration.",
						args, value -> value.isBlank() ? "Enter headless arguments (or -help)." : null);
				if (input.open() != Window.OK) { return null; }
				var copy = config.getWorkingCopy();
				copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_PROGRAM_ARGUMENTS, input.getValue());
				config = copy.doSave();
			}
			String launchMode = event.getParameter("gama.ui.devtools.launchMode");
			if ("profile".equals(launchMode)) {
				profileLaunch(shell, config, flavor);
				return null;
			}
			String mode = "debug".equals(launchMode) ? ILaunchManager.DEBUG_MODE : ILaunchManager.RUN_MODE;
			launchAfterWorkspaceRefresh(shell, config, mode);
		} catch (CoreException e) {
			ResourceUtils.log(e);
			MessageDialog.openError(shell, "Cannot launch GAMA", e.getStatus().getMessage());
		}
		return null;
	}

	/**
	 * Opens the profiling configuration dialog; when the user chooses Profile, applies the configured JFR settings to
	 * the configuration and launches it, then removes those settings again and opens the recording folder in the
	 * operating system once GAMA has terminated.
	 */
	private static void profileLaunch(final Shell shell, final ILaunchConfiguration config, final Flavor flavor) {
		JfrProfilingDialog dialog = new JfrProfilingDialog(shell, flavor);
		if (dialog.open() != Window.OK) { return; }
		try {
			IProject folder = JfrProfiling.profilingFolder();
			String fileName = dialog.recordingFileName();
			String recordingPath = folder.getLocation().append(fileName).toOSString();
			String originalVmArguments = config.getAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, "");
			ILaunchConfiguration toLaunch = JfrProfiling.installRecording(config, dialog.argument(), recordingPath);
			String configName = toLaunch.getName();
			String configTypeId = toLaunch.getType().getIdentifier();
			var manager = DebugPlugin.getDefault().getLaunchManager();
			var done = new AtomicBoolean();
			final ILaunch[] launched = new ILaunch[1];
			final ILaunchesListener2[] listener = new ILaunchesListener2[1];
			Runnable cleanup = () -> {
				if (!done.compareAndSet(false, true)) return;
				if (listener[0] != null) manager.removeLaunchListener(listener[0]);
				try {
					JfrProfiling.restoreVmArguments(config, originalVmArguments);
				} catch (CoreException e) {
					ResourceUtils.log(e);
				}
				JfrProfiling.openInOs(folder);
			};
			listener[0] = new ILaunchesListener2() {
				@Override
				public void launchesAdded(final ILaunch[] launches) {
					for (ILaunch launch : launches) {
						ILaunchConfiguration lc = launch.getLaunchConfiguration();
						if (lc != null && isSameConfiguration(lc, configName, configTypeId)) {
							launched[0] = launch;
							if (launch.isTerminated()) cleanup.run();
							return;
						}
					}
				}

				@Override
				public void launchesTerminated(final ILaunch[] launches) {
					if (launched[0] == null) return;
					for (ILaunch launch : launches) {
						if (launch == launched[0]) {
							cleanup.run();
							return;
						}
					}
				}

				@Override
				public void launchesChanged(final ILaunch[] launches) {}

				@Override
				public void launchesRemoved(final ILaunch[] launches) {}
			};
			manager.addLaunchListener(listener[0]);
			launchAfterWorkspaceRefresh(shell, toLaunch, ILaunchManager.RUN_MODE);
		} catch (CoreException e) {
			ResourceUtils.log(e);
			MessageDialog.openError(shell, "Cannot profile GAMA", e.getStatus().getMessage());
		}
	}

	/** Launch configurations have no public unique id; name within type is their identity. */
	private static boolean isSameConfiguration(final ILaunchConfiguration lc, final String name,
			final String typeId) {
		try {
			return name.equals(lc.getName()) && typeId.equals(lc.getType().getIdentifier());
		} catch (CoreException e) {
			return false;
		}
	}

	/** Refreshes the workspace recursively in a cancellable job, then launches the configuration. */
	public static void launchAfterWorkspaceRefresh(final Shell shell, final ILaunchConfiguration config,
			final String mode) {
		var root = ResourcesPlugin.getWorkspace().getRoot();
		Job refresh = Job.create("Refresh workspace before launching GAMA", monitor -> {
			try {
				root.refreshLocal(IResource.DEPTH_INFINITE, monitor);
				return Status.OK_STATUS;
			} catch (CoreException e) {
				return e.getStatus();
			}
		});
		refresh.setRule(root);
		refresh.setUser(true);
		ExplorerRefresh.after(refresh);
		refresh.addJobChangeListener(new JobChangeAdapter() {
			@Override
			public void done(final org.eclipse.core.runtime.jobs.IJobChangeEvent event) {
				IStatus status = event.getResult();
				if (status.matches(IStatus.CANCEL)) return;
				Display display = shell.getDisplay();
				if (display.isDisposed()) return;
				display.asyncExec(() -> {
					if (shell.isDisposed()) return;
					if (!status.isOK()) {
						CoreException error = new CoreException(status);
						ResourceUtils.log(error);
						MessageDialog.openError(shell, "Cannot launch GAMA", status.getMessage());
						return;
					}
					GamaStartupMonitor.install();
					DebugUITools.launch(config, mode);
				});
			}
		});
		PlatformUI.getWorkbench().getProgressService().showInDialog(shell, refresh);
		refresh.schedule();
	}
}
