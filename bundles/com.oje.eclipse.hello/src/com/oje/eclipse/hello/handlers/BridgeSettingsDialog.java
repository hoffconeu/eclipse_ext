package com.oje.eclipse.hello.handlers;

import com.oje.eclipse.hello.bridge.BridgeClient;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.osgi.framework.Bundle;

/** Shows the installed version and controls that apply only to the current reading session. */
final class BridgeSettingsDialog extends Dialog {
    private final BridgeClient bridge;
    private Button skipConfirmations;
    private Button directApply;

    BridgeSettingsDialog(Shell parent, BridgeClient bridge) {
        super(parent);
        this.bridge = bridge;
    }

    @Override
    protected void configureShell(Shell shell) {
        super.configureShell(shell);
        shell.setText("Oje.me - Einstellungen");
    }

    @Override
    protected Control createDialogArea(Composite parent) {
        Composite area = (Composite) super.createDialogArea(parent);
        Composite content = new Composite(area, SWT.NONE);
        content.setLayout(new GridLayout(1, false));
        content.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        Bundle bundle = Platform.getBundle("com.oje.eclipse.hello");
        addText(content, "Installierte Version: " + (bundle == null ? "unbekannt" : bundle.getVersion()));
        addText(content, "Codex-Lesezugriff: " + (bridge.isActive() ? "aktiv" : "nicht aktiv"));
        addText(content, "Problem-Marker: automatisch lesbar, solange der Codex-Lesezugriff aktiv ist."
            + " Dafuer erscheint keine Einzelabfrage. Die einmalige Freigabe beim Start der Lesesitzung bleibt erforderlich.");

        skipConfirmations = new Button(content, SWT.CHECK);
        skipConfirmations.setText("ADT-Links und Vorschlagsuebernahme ohne Einzel-Nachfrage");
        skipConfirmations.setSelection(bridge.skipsConfirmations());
        skipConfirmations.setEnabled(bridge.isActive());
        addText(content, "Gilt nur fuer diese Sitzung. Ein angezeigter Vorschlag benoetigt weiterhin"
            + " einen Klick zur Uebernahme; ADT-Links werden direkt geoeffnet.");

        directApply = new Button(content, SWT.CHECK);
        directApply.setText("Direkte Uebernahme in den Editorpuffer ohne Vorschau erlauben");
        directApply.setSelection(bridge.directlyApplies());
        directApply.setEnabled(bridge.isActive());
        addText(content, "Nur fuer zuvor gelesene, unveraenderte und beschreibbare Editoren."
            + " Kein automatisches Speichern oder Aktivieren in SAP.");
        addText(content, "ATC-Laeufe erfordern weiterhin eine eigene lokale Bestaetigung."
            + " Alle Optionen werden beim Stoppen des Lesezugriffs oder Eclipse-Neustart zurueckgesetzt.");
        return area;
    }

    private static void addText(Composite parent, String value) {
        Label label = new Label(parent, SWT.WRAP);
        label.setText(value);
        GridData layout = new GridData(SWT.FILL, SWT.CENTER, true, false);
        layout.widthHint = 520;
        label.setLayoutData(layout);
    }

    @Override
    protected void okPressed() {
        boolean skip = skipConfirmations.getSelection();
        boolean direct = directApply.getSelection();
        if (bridge.isActive()) {
            if (skip && !bridge.skipsConfirmations() && !MessageDialog.openConfirm(getShell(),
                "Nachfragen fuer diese Sitzung ausschalten?",
                "ADT-Links werden ohne weitere Rueckfrage geoeffnet. Bei angezeigten Vorschlaegen"
                    + " entfaellt die zweite Nachfrage nach deinem Uebernahme-Klick. Jetzt einschalten?")) return;
            if (direct && !bridge.directlyApplies() && !MessageDialog.openConfirm(getShell(),
                "Direktuebernahme fuer diese Sitzung einschalten?",
                "Codex kann den Text eines zuvor gelesenen, unveraenderten Editors ohne Vorschau"
                    + " und ohne weitere Nachfrage im Editorpuffer ersetzen. Eclipse speichert oder aktiviert"
                    + " den Code nicht in SAP. Jetzt einschalten?")) return;
            bridge.setSkipConfirmations(skip);
            bridge.setDirectApply(direct);
        }
        super.okPressed();
    }
}
