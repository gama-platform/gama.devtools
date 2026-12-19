/*******************************************************************************************************
 *
 * JfrRecordingDialog.java, in gama.ui.devtools, is part of the source code of the GAMA modeling and simulation
 * platform (v.2025-03).
 *
 * (c) 2007-2026 UMI 209 UMMISCO IRD/SU & Partners (IRIT, MIAT, ESPACE-DEV, CTU)
 *
 * Visit https://github.com/gama-platform/gama for license information and contacts.
 *
 ********************************************************************************************************/
package gama.ui.devtools.launch;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.eclipse.core.runtime.CoreException;
import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.ILaunchConfiguration;
import org.eclipse.jdt.launching.IJavaLaunchConfigurationConstants;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.jface.dialogs.TitleAreaDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

import gama.ui.devtools.launch.GamaLaunches.Flavor;
import gama.ui.devtools.util.ResourceUtils;

/**
 * Installs or removes a {@code -XX:StartFlightRecording} argument in a GAMA launch configuration,
 * with popular JFR presets and a custom option.
 */
public final class JfrRecordingDialog extends TitleAreaDialog {

	/** The JVM flag managed by this dialog. */
	static final String FLAG = "-XX:StartFlightRecording";

	private record Option(String label, String argument) {}

	private static final Option[] OPTIONS = {
			new Option("Default recording", FLAG),
			new Option("Profiling", FLAG + "=settings=profile"),
			new Option("Dump on exit", FLAG + "=dumponexit=true,filename=gama.jfr"),
			new Option("Record 60 seconds", FLAG + "=duration=60s,filename=gama.jfr,dumponexit=true"),
			new Option("Custom...", null) };

	private static final int REMOVE_ID = IDialogConstants.CLIENT_ID + 1;

	private Combo configuration;
	private List<ILaunchConfiguration> configurations = List.of();
	private Combo preset;
	private Text custom;
	private Label status;

	public JfrRecordingDialog(final Shell shell) {
		super(shell);
	}

	@Override
	protected Control createDialogArea(final Composite parent) {
		Composite area = (Composite) super.createDialogArea(parent);
		setTitle("JFR Recording");
		setMessage("Install or remove a -XX:StartFlightRecording argument in a GAMA launch configuration.");
		Composite content = new Composite(area, SWT.NONE);
		content.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
		content.setLayout(new GridLayout(2, false));
		new Label(content, SWT.NONE).setText("Launch configuration:");
		configuration = new Combo(content, SWT.READ_ONLY);
		configuration.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		new Label(content, SWT.NONE).setText("Recording:");
		preset = new Combo(content, SWT.READ_ONLY);
		preset.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		for (Option option : OPTIONS) { preset.add(option.label()); }
		custom = new Text(content, SWT.BORDER);
		custom.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
		custom.setMessage("e.g. settings=profile,filename=gama.jfr,maxsize=100m");
		custom.setEnabled(false);
		status = new Label(content, SWT.WRAP);
		status.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
		Label explanation = new Label(content, SWT.WRAP);
		explanation.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
		explanation.setText("Installing replaces any recording already present in the configuration. "
				+ "Other VM arguments are preserved.");
		configuration.addListener(SWT.Selection, e -> refresh());
		preset.addListener(SWT.Selection, e -> custom.setEnabled(isCustom()));
		configuration.setEnabled(false);
		preset.select(0);
		refresh();
		return area;
	}

	private boolean isCustom() { return preset.getSelectionIndex() == OPTIONS.length - 1; }

	private void refresh() {
		try {
			configurations = GamaLaunches.configurations();
			configuration.removeAll();
			int index = 0;
			for (int i = 0; i < configurations.size(); i++) {
				configuration.add(configurations.get(i).getName());
				if (configurations.get(i).equals(GamaLaunches.mapped(Flavor.GUI))) { index = i; }
			}
			if (configurations.isEmpty()) configuration.add("No GAMA launch configuration");
			else configuration.select(index);
			configuration.setEnabled(!configurations.isEmpty());
			refreshStatus();
			setErrorMessage(null);
		} catch (CoreException e) { error(e); }
	}

	private void refreshStatus() {
		try {
			String current = selected() == null ? null
					: selected().getAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, "");
			List<String> installed = new ArrayList<>();
			for (String argument : DebugPlugin.parseArguments(current == null ? "" : current)) {
				if (argument.startsWith(FLAG)) installed.add(argument);
			}
			status.setText(installed.isEmpty() ? "No JFR recording is installed."
					: "Installed: " + String.join(" ", installed));
		} catch (CoreException e) { error(e); }
	}

	private ILaunchConfiguration selected() {
		int index = configuration.getSelectionIndex();
		return index < 0 ? null : configurations.get(index);
	}

	private String recordingArgument() {
		int index = preset.getSelectionIndex();
		if (index < 0 || !isCustom()) return OPTIONS[Math.max(index, 0)].argument();
		String text = custom.getText().strip();
		if (text.isEmpty()) return FLAG;
		return text.startsWith(FLAG) ? text : FLAG + "=" + text;
	}

	@Override
	protected void buttonPressed(final int buttonId) {
		if (buttonId == REMOVE_ID) { apply(false); return; }
		if (buttonId == IDialogConstants.OK_ID) {
			if (selected() == null) {
				setErrorMessage("Configure a GAMA launch first, with GAMA > Run... > Configure runs...");
				return;
			}
			if (isCustom() && custom.getText().strip().contains(" ")) {
				setErrorMessage("Enter JFR options without spaces, e.g. settings=profile,filename=gama.jfr");
				return;
			}
			apply(true);
			return;
		}
		super.buttonPressed(buttonId);
	}

	private void apply(final boolean install) {
		try {
			ILaunchConfiguration config = selected();
			if (config == null) return;
			var copy = config.getWorkingCopy();
			String current = copy.getAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, "");
			List<String> args = new ArrayList<>(Arrays.asList(DebugPlugin.parseArguments(current)));
			boolean present = args.removeIf(argument -> argument.startsWith(FLAG));
			if (install) args.add(recordingArgument());
			copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS,
					DebugPlugin.renderArguments(args.toArray(String[]::new), null));
			copy.doSave();
			if (install) {
				MessageDialog.openInformation(getShell(), "JFR Recording",
						"Installed " + recordingArgument() + "\nin " + config.getName() + ".");
			} else if (present) {
				MessageDialog.openInformation(getShell(), "JFR Recording",
						"Removed the JFR recording from " + config.getName() + ".");
			} else {
				MessageDialog.openWarning(getShell(), "JFR Recording",
						"No JFR recording was installed in " + config.getName() + ".");
			}
			close();
		} catch (CoreException e) { error(e); }
	}

	private void error(final CoreException e) {
		ResourceUtils.log(e);
		setErrorMessage(e.getStatus().getMessage());
	}

	@Override
	protected void createButtonsForButtonBar(final Composite parent) {
		createButton(parent, IDialogConstants.OK_ID, "Install recording", true);
		createButton(parent, REMOVE_ID, "Remove recording", false);
		createButton(parent, IDialogConstants.CANCEL_ID, IDialogConstants.CANCEL_LABEL, false);
	}
}