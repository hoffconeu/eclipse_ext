package com.oje.eclipse.hello.views;

import com.oje.eclipse.hello.bridge.BridgeClient;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.core.runtime.IStatus;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.Status;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.ScrolledComposite;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.program.Program;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Text;
import org.eclipse.ui.handlers.IHandlerService;
import org.eclipse.ui.part.ViewPart;
import org.osgi.framework.Bundle;

/** Local, dockable controls. Nothing here starts a reading session automatically. */
public final class BridgeControlView extends ViewPart {
    public static final String ID = "com.oje.eclipse.hello.views.control";
    private static final String PAIR_URL = "https://eclipse-ext.pages.dev/commands-eclipse-pair.html";
    private final BridgeClient bridge = BridgeClient.get();
    private Composite content;
    private Label sessionStatus;
    private Label feedback;
    private Text pairingCode;
    private Button copyCode;
    private Button pairButton;
    private Button consent;
    private Button startButton;
    private Button stopButton;
    private Button skipAcknowledgement;
    private Button skipMode;
    private Button directAcknowledgement;
    private Button directMode;
    private boolean busy;
    private boolean lastActive;

    @Override
    public void createPartControl(Composite parent) {
        ScrolledComposite scroller = new ScrolledComposite(parent, SWT.V_SCROLL | SWT.H_SCROLL);
        scroller.setExpandHorizontal(true);
        scroller.setExpandVertical(true);
        content = new Composite(scroller, SWT.NONE);
        GridLayout layout = new GridLayout(1, false);
        layout.marginWidth = 12;
        layout.marginHeight = 12;
        layout.verticalSpacing = 10;
        content.setLayout(layout);

        Bundle bundle = Platform.getBundle("com.oje.eclipse.hello");
        label(content, "Oje.me-Steuerung  |  Version " + (bundle == null ? "unbekannt" : bundle.getVersion()));
        sessionStatus = label(content, "");
        feedback = label(content, "Bereit.");

        Group pairing = group("Geraet koppeln");
        label(pairing, "Kopplung allein gibt keine Editorinhalte frei. Der Code wird nur hier angezeigt.");
        pairButton = button(pairing, "Neuen Kopplungscode erzeugen", () -> pair());
        pairingCode = new Text(pairing, SWT.BORDER | SWT.READ_ONLY);
        pairingCode.setLayoutData(fill());
        Composite pairingActions = row(pairing);
        copyCode = button(pairingActions, "Code kopieren", () -> copyCode());
        button(pairingActions, "Kopplungsseite oeffnen", () -> Program.launch(PAIR_URL));

        Group session = group("Codex-Lesezugriff");
        label(session, "Eine aktive Sitzung erlaubt Codex, aktuell und spaeter geoeffnete Texteditoren"
            + " aufzulisten und deren Inhalt auf Anfrage zu lesen, auch ungespeicherte Aenderungen."
            + " Problem-Marker im ganzen Workspace sind dann ohne Einzelabfrage lesbar.");
        label(session, "Codex kann verschluesselte Vorschlaege fuer zuvor gelesene Editoren und ADT-Links"
            + " senden. Ohne die unten gesondert aktivierten Modi erfordern Links und Uebernahmen"
            + " lokale Bestaetigungen. Ein ATC-Lauf braucht immer eine eigene Freigabe."
            + " Kein automatisches SAP-Speichern oder Aktivieren.");
        label(session, "Die Sitzung endet beim Stoppen oder Schliessen von Eclipse."
            + " Vor echtem Firmeninhalt Plug-in und Schluessel-Fingerprints unabhaengig pruefen.");
        label(session, "Empfaenger-Schluessel SHA-256: " + BridgeClient.recipientFingerprint());
        label(session, "Server-Signatur-Schluessel SHA-256: " + BridgeClient.serverFingerprint());
        consent = check(session, "Ich gebe diesen Codex-Lesezugriff fuer die laufende Eclipse-Sitzung frei.");
        consent.addListener(SWT.Selection, event -> refresh());
        Composite sessionActions = row(session);
        startButton = button(sessionActions, "Lesezugriff starten", () -> start());
        stopButton = button(sessionActions, "Lesezugriff stoppen", () -> stop());

        Group options = group("Sitzungsoptionen");
        label(options, "Diese Optionen sind nur bei aktivem Lesezugriff verfuegbar und werden"
            + " beim Stoppen oder Eclipse-Neustart zurueckgesetzt.");
        skipAcknowledgement = check(options, "Ich verstehe: ADT-Links werden ohne Nachfrage geoeffnet;"
            + " nach meinem Uebernahme-Klick entfaellt die zweite Frage.");
        skipAcknowledgement.addListener(SWT.Selection, event -> {
            if (!skipAcknowledgement.getSelection() && bridge.skipsConfirmations()) bridge.setSkipConfirmations(false);
            refresh();
        });
        skipMode = check(options, "ADT-Links und manuelle Vorschlagsuebernahme ohne Einzel-Nachfrage");
        skipMode.addListener(SWT.Selection, event -> changeMode(skipMode, true));
        directAcknowledgement = check(options, "Ich verstehe: Codex darf einen zuvor gelesenen,"
            + " unveraenderten Editorpuffer ohne Vorschau ersetzen; SAP wird nicht gespeichert/aktiviert.");
        directAcknowledgement.addListener(SWT.Selection, event -> {
            if (!directAcknowledgement.getSelection() && bridge.directlyApplies()) bridge.setDirectApply(false);
            refresh();
        });
        directMode = check(options, "Direkte Uebernahme in den Editorpuffer ohne Vorschau erlauben");
        directMode.addListener(SWT.Selection, event -> changeMode(directMode, false));
        label(options, "Problems-Lesen: automatisch in der aktiven Sitzung."
            + " ATC-Start: weiterhin mit gesonderter lokaler Freigabe.");

        Group tests = group("Lokale Tests");
        label(tests, "Diese Tests zeigen ihr Ergebnis noch in einem Dialog; sie senden keinen ABAP-Quelltext.");
        button(tests, "ABAP-Auswahl pruefen", () -> runCommand("checkSelection"));
        button(tests, "Verschluesselung mit Testtext pruefen", () -> runCommand("cryptoTest"));
        button(tests, "Teams-Popups pruefen", () -> runCommand("teamsPopupProbe"));
        button(tests, "Hello World", () -> runCommand("sayHello"));

        scroller.setContent(content);
        scroller.setMinSize(content.computeSize(560, SWT.DEFAULT));
        content.addListener(SWT.Resize, event -> scroller.setMinSize(content.computeSize(560, SWT.DEFAULT)));
        refresh();
        scheduleRefresh();
    }

    private Group group(String title) {
        Group group = new Group(content, SWT.NONE);
        group.setText(title);
        group.setLayout(new GridLayout(1, false));
        group.setLayoutData(fill());
        return group;
    }

    private static GridData fill() { return new GridData(SWT.FILL, SWT.CENTER, true, false); }

    private static Label label(Composite parent, String value) {
        Label label = new Label(parent, SWT.WRAP);
        label.setText(value);
        GridData data = fill();
        data.widthHint = 530;
        label.setLayoutData(data);
        return label;
    }

    private static Composite row(Composite parent) {
        Composite row = new Composite(parent, SWT.NONE);
        row.setLayout(new GridLayout(2, false));
        row.setLayoutData(fill());
        return row;
    }

    private static Button button(Composite parent, String caption, Runnable action) {
        Button button = new Button(parent, SWT.PUSH);
        button.setText(caption);
        button.addListener(SWT.Selection, event -> action.run());
        return button;
    }

    private static Button check(Composite parent, String caption) {
        Button button = new Button(parent, SWT.CHECK | SWT.WRAP);
        button.setText(caption);
        GridData data = fill();
        data.widthHint = 530;
        button.setLayoutData(data);
        return button;
    }

    private void pair() {
        runRemote("Kopplungscode wird erzeugt...", () -> bridge.pair(), code -> {
            pairingCode.setText(code);
            feedback.setText("Code erzeugt. Bitte auf der Kopplungsseite bestaetigen.");
        });
    }

    private void start() {
        if (!consent.getSelection() || bridge.isActive()) return;
        runRemote("Lesezugriff wird gestartet...", () -> {
            bridge.start();
            return "";
        }, ignored -> {
            consent.setSelection(false);
            feedback.setText("Lesezugriff aktiv.");
        });
    }

    private void stop() {
        bridge.stop();
        consent.setSelection(false);
        skipAcknowledgement.setSelection(false);
        directAcknowledgement.setSelection(false);
        feedback.setText("Lesezugriff beendet.");
        refresh();
    }

    private void changeMode(Button toggle, boolean skip) {
        try {
            if (skip) bridge.setSkipConfirmations(toggle.getSelection());
            else bridge.setDirectApply(toggle.getSelection());
            feedback.setText("Sitzungsoption aktualisiert.");
        } catch (Exception failure) {
            feedback.setText("Nicht geaendert: " + failure.getMessage());
        }
        refresh();
    }

    private void copyCode() {
        if (pairingCode.getText().isEmpty()) return;
        Clipboard clipboard = new Clipboard(content.getDisplay());
        try {
            clipboard.setContents(new Object[] {pairingCode.getText()},
                new org.eclipse.swt.dnd.Transfer[] {TextTransfer.getInstance()});
            feedback.setText("Kopplungscode kopiert.");
        } finally {
            clipboard.dispose();
        }
    }

    private void runCommand(String name) {
        try {
            IHandlerService handlers = getSite().getService(IHandlerService.class);
            handlers.executeCommand("com.oje.eclipse.hello.commands." + name, null);
        } catch (Exception failure) {
            feedback.setText("Test fehlgeschlagen: " + failure.getMessage());
        }
    }

    private interface RemoteAction { String run() throws Exception; }
    private interface RemoteSuccess { void accept(String value); }

    private void runRemote(String message, RemoteAction action, RemoteSuccess success) {
        if (busy) return;
        busy = true;
        feedback.setText(message);
        refresh();
        Display display = content.getDisplay();
        new Job("Oje.me-Verbindung") {
            @Override
            protected IStatus run(IProgressMonitor monitor) {
                try {
                    String value = action.run();
                    display.asyncExec(() -> {
                        if (content.isDisposed()) return;
                        busy = false;
                        success.accept(value);
                        refresh();
                    });
                } catch (Exception failure) {
                    display.asyncExec(() -> {
                        if (content.isDisposed()) return;
                        busy = false;
                        feedback.setText("Vorgang fehlgeschlagen: " + failure.getMessage());
                        refresh();
                    });
                }
                return Status.OK_STATUS;
            }
        }.schedule();
    }

    private void refresh() {
        if (content == null || content.isDisposed()) return;
        boolean active = bridge.isActive();
        if (active != lastActive) {
            consent.setSelection(false);
            skipAcknowledgement.setSelection(false);
            directAcknowledgement.setSelection(false);
            lastActive = active;
        }
        sessionStatus.setText(active ? "Codex-Lesezugriff: AKTIV" : "Codex-Lesezugriff: nicht aktiv");
        pairButton.setEnabled(!active && !busy);
        copyCode.setEnabled(!pairingCode.getText().isEmpty());
        consent.setEnabled(!active && !busy);
        startButton.setEnabled(!active && !busy && consent.getSelection());
        stopButton.setEnabled(active && !busy);
        skipAcknowledgement.setEnabled(active && !busy);
        skipMode.setSelection(bridge.skipsConfirmations());
        skipMode.setEnabled(active && !busy
            && (skipAcknowledgement.getSelection() || bridge.skipsConfirmations()));
        directAcknowledgement.setEnabled(active && !busy);
        directMode.setSelection(bridge.directlyApplies());
        directMode.setEnabled(active && !busy
            && (directAcknowledgement.getSelection() || bridge.directlyApplies()));
        sessionStatus.getParent().layout(true, true);
    }

    private void scheduleRefresh() {
        Display display = content.getDisplay();
        display.timerExec(2000, () -> {
            if (content == null || content.isDisposed()) return;
            refresh();
            scheduleRefresh();
        });
    }

    @Override
    public void setFocus() { if (startButton != null && !startButton.isDisposed()) startButton.setFocus(); }
}
