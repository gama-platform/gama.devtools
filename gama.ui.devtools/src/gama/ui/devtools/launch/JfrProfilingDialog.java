/*******************************************************************************************************
 *
 * JfrProfilingDialog.java, in gama.ui.devtools, is part of the source code of the GAMA modeling and simulation
 * platform (v.2025-03).
 *
 * (c) 2007-2026 UMI 209 UMMISCO IRD/SU & Partners (IRIT, MIAT, ESPACE-DEV, CTU)
 *
 * Visit https://github.com/gama-platform/gama for license information and contacts.
 *
 ********************************************************************************************************/
package gama.ui.devtools.launch;

import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.IPath;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.TitleAreaDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

import gama.ui.devtools.launch.GamaLaunches.Flavor;

/**
 * Configures the JFR recording used by the Run... &gt; Profile GUI / Profile Headless commands: the option fields
 * rebuild the {@code -XX:StartFlightRecording} argument, which can also be edited directly. Choosing Profile launches
 * GAMA with that argument; the caller removes it from the launch configuration once GAMA terminates.
 */
public final class JfrProfilingDialog extends TitleAreaDialog {

	private final Flavor flavor;
	private final String fileName;
	private String confirmedArgument;
	private Text duration;
	private Text delay;
	private Text maxsize;
	private Button dumpOnExit;
	private Text argument;

	/** Preference keys remembering the last dialog settings across openings. */
	private static final String PREF_DURATION = JfrProfiling.PREF_DURATION;
	private static final String PREF_DELAY = JfrProfiling.PREF_DELAY;
	private static final String PREF_MAXSIZE = JfrProfiling.PREF_MAXSIZE;
	private static final String PREF_DUMP_ON_EXIT = JfrProfiling.PREF_DUMP_ON_EXIT;

	private org.osgi.service.prefs.Preferences prefs() {
		return JfrProfiling.prefs();
	}

	public JfrProfilingDialog(final Shell shell, final Flavor flavor) {
		super(shell);
		this.flavor = flavor;
		this.fileName = JfrProfiling.recordingFileName(flavor);
	}

	/** The recording file name chosen for this profiling session. */
	public String recordingFileName() {
		return fileName;
	}

	/** The recording argument confirmed when the dialog closed; the widgets are disposed afterwards. */
	public String argument() {
		return confirmedArgument;
	}

	@Override
	protected Control createDialogArea(final Composite parent) {
		Composite area = (Composite) super.createDialogArea(parent);
		setTitle("Profile GAMA " + flavor.label);
		setMessage("Configure the JFR recording, then choose Profile to launch GAMA. The recording settings are "
				+ "removed from the launch configuration once GAMA terminates.");
		Composite content = new Composite(area, SWT.NONE);
		content.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
		content.setLayout(new GridLayout(2, false));

		Group group = new Group(content, SWT.NONE);
		group.setText("JFR options");
		group.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true, 2, 1));
		Composite options = group;
		options.setLayout(new GridLayout(2, false));

		new Label(options, SWT.NONE).setText("Duration:");
		duration = text(options, "e.g. 60s");

		new Label(options, SWT.NONE).setText("Delay:");
		delay = text(options, "start the recording after e.g. 10s");

		new Label(options, SWT.NONE).setText("Max size:");
		maxsize = text(options, "e.g. 100m");

		new Label(options, SWT.NONE).setText("");
		dumpOnExit = new Button(options, SWT.CHECK);
		dumpOnExit.setText("Dump on exit");
		dumpOnExit.addListener(SWT.Selection, e -> updateArgument());

		new Label(options, SWT.NONE).setText("VM argument:");
		argument = new Text(options, SWT.BORDER);
		argument.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		argument.setMessage("-XX:StartFlightRecording=...");

		Label recording = new Label(content, SWT.WRAP);
		recording.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
		recording.setText("The recording will be saved to " + recordingLocation() + ".");

		restore();
		return area;
	}

	/** Where the recording will be saved, e.g. /path/to/workspace/GAMA Profiling/GAMA-JFR-GUI-....jfr. */
	private String recordingLocation() {
		IPath workspace = ResourcesPlugin.getWorkspace().getRoot().getLocation();
		if (workspace == null) { return JfrProfiling.FOLDER_NAME + "/" + fileName; }
		return workspace.append(JfrProfiling.FOLDER_NAME).append(fileName).toOSString();
	}

	private Text text(final Composite parent, final String message) {
		Text field = new Text(parent, SWT.BORDER);
		field.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
		field.setMessage(message);
		field.addListener(SWT.Modify, e -> updateArgument());
		return field;
	}

	/** Rebuilds the VM argument from the option fields. The recording filename is chosen automatically. */
	private void updateArgument() {
		argument.setText(JfrProfiling.buildArgument(duration.getText(), delay.getText(), maxsize.getText(), null,
				dumpOnExit.getSelection()));
	}

	/** Restores the option fields from the last profiling, or applies the defaults. */
	private void restore() {
		if (prefs().get(PREF_DURATION, null) == null) {
			duration.setText("60s");
			delay.setText("10s");
			maxsize.setText("");
			dumpOnExit.setSelection(true);
		} else {
			duration.setText(prefs().get(PREF_DURATION, ""));
			delay.setText(prefs().get(PREF_DELAY, ""));
			maxsize.setText(prefs().get(PREF_MAXSIZE, ""));
			dumpOnExit.setSelection(prefs().getBoolean(PREF_DUMP_ON_EXIT, false));
		}
		updateArgument();
	}

	/** Remembers the current fields so the next opening restores them. */
	private void persist() {
		var preferences = prefs();
		preferences.put(PREF_DURATION, duration.getText());
		preferences.put(PREF_DELAY, delay.getText());
		preferences.put(PREF_MAXSIZE, maxsize.getText());
		preferences.putBoolean(PREF_DUMP_ON_EXIT, dumpOnExit.getSelection());
	}

	@Override
	protected void buttonPressed(final int buttonId) {
		if (buttonId == IDialogConstants.OK_ID) {
			if (argument.getText().strip().contains(" ")) {
				setErrorMessage("The VM argument must not contain spaces, e.g. -XX:StartFlightRecording=settings=profile");
				return;
			}
			persist();
			confirmedArgument = argument.getText().strip();
			okPressed();
			return;
		}
		super.buttonPressed(buttonId);
	}

	@Override
	protected void createButtonsForButtonBar(final Composite parent) {
		createButton(parent, IDialogConstants.OK_ID, "Profile", true);
		createButton(parent, IDialogConstants.CANCEL_ID, IDialogConstants.CANCEL_LABEL, false);
	}
}