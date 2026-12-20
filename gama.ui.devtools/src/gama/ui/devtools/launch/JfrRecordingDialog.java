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
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

import gama.ui.devtools.GamaDevToolsActivator;
import gama.ui.devtools.launch.GamaLaunches.Flavor;
import gama.ui.devtools.util.ResourceUtils;

/**
 * Installs or removes a {@code -XX:StartFlightRecording} argument in a GAMA launch configuration.
 * Profiles preselect the option fields; editing any field rebuilds the argument text, which can
 * also be edited directly.
 */
public final class JfrRecordingDialog extends TitleAreaDialog {

	/** The JVM flag managed by this dialog. */
	static final String FLAG = "-XX:StartFlightRecording";

	/** A popular recording configuration, expressed with the dialog's option fields. */
	private record Profile(String label, String settings, String duration, String delay, String maxsize,
			String filename, boolean dumpOnExit) {}

	private static final Profile[] PROFILES = {
			new Profile("Default recording", "", "", "", "", "", false),
			new Profile("Profiling", "profile", "", "", "", "", false),
			new Profile("Record 60 seconds", "", "60s", "", "", "gama.jfr", true),
			new Profile("Dump on exit", "", "", "", "", "gama.jfr", true) };

	private static final int REMOVE_ID = IDialogConstants.CLIENT_ID + 1;

	private Combo configuration;
	private List<ILaunchConfiguration> configurations = List.of();
	private Combo profile;
	private Combo settings;
	private Text duration;
	private Text delay;
	private Text maxsize;
	private Text filename;
	private Button dumpOnExit;
	private Text argument;
	private Label status;
	private boolean applying;
	private boolean firstRefresh = true;

	/** Preference keys remembering the last dialog settings across openings. */
	private static final String PREF_CONFIG = "jfr.config";
	private static final String PREF_PROFILE = "jfr.profile";
	private static final String PREF_SETTINGS = "jfr.settings";
	private static final String PREF_DURATION = "jfr.duration";
	private static final String PREF_DELAY = "jfr.delay";
	private static final String PREF_MAXSIZE = "jfr.maxsize";
	private static final String PREF_FILENAME = "jfr.filename";
	private static final String PREF_DUMP_ON_EXIT = "jfr.dumpOnExit";

	private org.osgi.service.prefs.Preferences prefs() {
		return org.eclipse.core.runtime.preferences.InstanceScope.INSTANCE
				.getNode(GamaDevToolsActivator.PLUGIN_ID);
	}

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
		status = new Label(content, SWT.WRAP);
		status.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));

		Group group = new Group(content, SWT.NONE);
		group.setText("JFR options");
		group.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 2, 1));
		Composite options = group;
		options.setLayout(new GridLayout(2, false));

		new Label(options, SWT.NONE).setText("Profile:");
		profile = new Combo(options, SWT.READ_ONLY);
		profile.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		for (Profile p : PROFILES) { profile.add(p.label()); }
		profile.select(0);
		profile.addListener(SWT.Selection, e -> applyProfile(PROFILES[profile.getSelectionIndex()]));

		new Label(options, SWT.NONE).setText("Settings:");
		settings = combo(options);
		settings.add("(default)");
		settings.add("profile");
		settings.select(0);
		settings.addListener(SWT.Selection, e -> updateArgument());

		new Label(options, SWT.NONE).setText("Duration:");
		duration = text(options, "e.g. 60s");

		new Label(options, SWT.NONE).setText("Delay:");
		delay = text(options, "start the recording after e.g. 10s");

		new Label(options, SWT.NONE).setText("Max size:");
		maxsize = text(options, "e.g. 100m");

		new Label(options, SWT.NONE).setText("Filename:");
		filename = text(options, "e.g. gama.jfr");

		new Label(options, SWT.NONE).setText("");
		dumpOnExit = new Button(options, SWT.CHECK);
		dumpOnExit.setText("Dump on exit");
		dumpOnExit.addListener(SWT.Selection, e -> updateArgument());

		new Label(options, SWT.NONE).setText("VM argument:");
		argument = new Text(options, SWT.BORDER);
		argument.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		argument.setMessage("-XX:StartFlightRecording=...");

		Label explanation = new Label(content, SWT.WRAP);
		explanation.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
		explanation.setText("Pick a profile, then fine-tune the fields: the argument is rebuilt from them.\n"
				+ "The argument can also be typed directly. Installing replaces any recording already present\n"
				+ "in the configuration; other VM arguments are preserved.");
		configuration.addListener(SWT.Selection, e -> refresh());
		configuration.setEnabled(false);
		refresh();
		restore();
		return area;
	}

	private Combo combo(final Composite parent) {
		Combo box = new Combo(parent, SWT.READ_ONLY);
		box.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		return box;
	}

	private Text text(final Composite parent, final String message) {
		Text field = new Text(parent, SWT.BORDER);
		field.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		field.setMessage(message);
		field.addListener(SWT.Modify, e -> updateArgument());
		return field;
	}

	/** Fills the option fields with a profile and rebuilds the argument. */
	private void applyProfile(final Profile profile) {
		applying = true;
		settings.select(profile.settings().isEmpty() ? 0 : 1);
		duration.setText(profile.duration());
		delay.setText(profile.delay());
		maxsize.setText(profile.maxsize());
		filename.setText(profile.filename());
		dumpOnExit.setSelection(profile.dumpOnExit());
		applying = false;
		updateArgument();
	}

	/** Rebuilds the VM argument from the option fields. */
	private void updateArgument() {
		List<String> options = new ArrayList<>();
		if (settings.getSelectionIndex() == 1) { options.add("settings=profile"); }
		add(options, "delay", delay.getText());
		add(options, "duration", duration.getText());
		add(options, "maxsize", maxsize.getText());
		add(options, "filename", filename.getText());
		if (dumpOnExit.getSelection()) { options.add("dumponexit=true"); }
		argument.setText(options.isEmpty() ? FLAG : FLAG + "=" + String.join(",", options));
	}

	private static void add(final List<String> options, final String name, final String value) {
		if (!value.strip().isEmpty()) { options.add(name + "=" + value.strip()); }
	}

	private void refresh() {
		try {
			configurations = GamaLaunches.configurations();
			String previous = configuration.getSelectionIndex() >= 0
					? configuration.getItem(configuration.getSelectionIndex()) : null;
			configuration.removeAll();
			int index = 0;
			for (int i = 0; i < configurations.size(); i++) {
				configuration.add(configurations.get(i).getName());
				if (configurations.get(i).equals(GamaLaunches.mapped(Flavor.GUI))) { index = i; }
			}
			int remembered = firstRefresh ? rememberedConfiguration() : -1;
			firstRefresh = false;
			if (remembered >= 0) { index = remembered; }
			if (configurations.isEmpty()) { configuration.add("No GAMA launch configuration"); }
			else if (previous != null) {
				int restored = configuration.indexOf(previous);
				configuration.select(restored < 0 ? index : restored);
			} else { configuration.select(index); }
			configuration.setEnabled(!configurations.isEmpty());
			refreshStatus();
			setErrorMessage(null);
		} catch (CoreException e) { error(e); }
	}

	/** The index of the configuration remembered at the last apply, or -1 when unknown or gone. */
	private int rememberedConfiguration() {
		String memento = prefs().get(PREF_CONFIG, "");
		if (memento.isEmpty()) { return -1; }
		try {
			ILaunchConfiguration config =
					DebugPlugin.getDefault().getLaunchManager().getLaunchConfiguration(memento);
			if (!config.exists()) { return -1; }
			for (int i = 0; i < configurations.size(); i++) {
				if (configurations.get(i).equals(config)) { return i; }
			}
		} catch (CoreException e) { ResourceUtils.log(e); }
		return -1;
	}

	/** Restores the option fields and profile from the last apply, or applies the default profile. */
	private void restore() {
		if (prefs().get(PREF_DURATION, null) == null) { applyProfile(PROFILES[0]); return; }
		applying = true;
		int stored = prefs().getInt(PREF_PROFILE, 0);
		if (stored >= 0 && stored < PROFILES.length) { profile.select(stored); }
		settings.select(Math.max(prefs().getInt(PREF_SETTINGS, 0), 0));
		duration.setText(prefs().get(PREF_DURATION, ""));
		delay.setText(prefs().get(PREF_DELAY, ""));
		maxsize.setText(prefs().get(PREF_MAXSIZE, ""));
		filename.setText(prefs().get(PREF_FILENAME, ""));
		dumpOnExit.setSelection(prefs().getBoolean(PREF_DUMP_ON_EXIT, false));
		applying = false;
		updateArgument();
	}

	/** Remembers the current fields and configuration so the next opening restores them. */
	private void persist() throws CoreException {
		var preferences = prefs();
		ILaunchConfiguration config = selected();
		if (config != null) { preferences.put(PREF_CONFIG, config.getMemento()); }
		preferences.putInt(PREF_PROFILE, profile.getSelectionIndex());
		preferences.putInt(PREF_SETTINGS, settings.getSelectionIndex());
		preferences.put(PREF_DURATION, duration.getText());
		preferences.put(PREF_DELAY, delay.getText());
		preferences.put(PREF_MAXSIZE, maxsize.getText());
		preferences.put(PREF_FILENAME, filename.getText());
		preferences.putBoolean(PREF_DUMP_ON_EXIT, dumpOnExit.getSelection());
	}

	private void refreshStatus() {
		try {
			String current = selected() == null ? null
					: selected().getAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, "");
			List<String> installed = new ArrayList<>();
			for (String arg : DebugPlugin.parseArguments(current == null ? "" : current)) {
				if (arg.startsWith(FLAG)) { installed.add(arg); }
			}
			status.setText(installed.isEmpty() ? "No JFR recording is installed."
					: "Installed: " + String.join(" ", installed));
		} catch (CoreException e) { error(e); }
	}

	private ILaunchConfiguration selected() {
		int index = configuration.getSelectionIndex();
		return index < 0 ? null : configurations.get(index);
	}

	@Override
	protected void buttonPressed(final int buttonId) {
		if (buttonId == REMOVE_ID) { apply(false); return; }
		if (buttonId == IDialogConstants.OK_ID) {
			if (selected() == null) {
				setErrorMessage("Configure a GAMA launch first, with GAMA > Run... > Configure runs...");
				return;
			}
			if (argument.getText().strip().contains(" ")) {
				setErrorMessage("The VM argument must not contain spaces, e.g. -XX:StartFlightRecording=settings=profile");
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
			if (config == null) { return; }
			String recording = argument.getText().strip();
			if (recording.isEmpty()) { recording = FLAG; }
			var copy = config.getWorkingCopy();
			String current = copy.getAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS, "");
			List<String> args = new ArrayList<>(Arrays.asList(DebugPlugin.parseArguments(current)));
			boolean present = args.removeIf(arg -> arg.startsWith(FLAG));
			if (install) { args.add(recording); }
			copy.setAttribute(IJavaLaunchConfigurationConstants.ATTR_VM_ARGUMENTS,
					DebugPlugin.renderArguments(args.toArray(String[]::new), null));
			copy.doSave();
			persist();
			if (install) {
				MessageDialog.openInformation(getShell(), "JFR Recording",
						"Installed " + recording + "\nin " + config.getName() + ".");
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