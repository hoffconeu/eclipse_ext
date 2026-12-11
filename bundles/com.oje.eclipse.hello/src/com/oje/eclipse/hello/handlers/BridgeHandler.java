package com.oje.eclipse.hello.handlers;

import com.oje.eclipse.hello.bridge.BridgeClient;
import org.eclipse.core.commands.AbstractHandler;
import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.ui.handlers.HandlerUtil;
import com.oje.eclipse.hello.views.BridgeControlView;

/** Explicit pairing and session controls; never approves access on startup. */
public final class BridgeHandler extends AbstractHandler {
    @Override
    public Object execute(ExecutionEvent event) throws ExecutionException {
        BridgeClient bridge = BridgeClient.get();
        try {
            String command = event.getCommand().getId();
            if (command.endsWith(".settings")) {
                HandlerUtil.getActiveWorkbenchWindow(event).getActivePage().showView(BridgeControlView.ID);
            } else if (command.endsWith(".pairBridge")) {
                String code = bridge.pair();
                MessageDialog.openInformation(HandlerUtil.getActiveShell(event), "OJE Codex koppeln",
                    "Oeffne https://eclipse-ext.pages.dev/commands-eclipse-pair.html nach dem Access-Login."
                        + "\n\nKopplungscode: " + code + "\n\nDanach separat 'Codex-Lesezugriff starten' waehlen.");
            } else if (command.endsWith(".startBridge")) {
                if (bridge.isActive()) {
                    MessageDialog.openInformation(HandlerUtil.getActiveShell(event), "OJE Codex", "Lesezugriff ist bereits aktiv.");
                    return null;
                }
                boolean accepted = MessageDialog.openConfirm(HandlerUtil.getActiveShell(event),
                    "OJE Codex-Lesezugriff bis Eclipse-Ende freigeben?",
                    "Codex darf ALLE aktuell und spaeter geoeffneten Texteditoren auflisten und deren Inhalt"
                        + " auf Anfrage lesen, auch ungespeicherte Aenderungen. Codex kann waehrend der Sitzung"
                        + " verschluesselte Textvorschlaege fuer zuvor gelesene Editoren senden."
                        + " Vorschlaege erfordern normalerweise einen lokalen Uebernahme-Klick."
                        + " Ein separater, ausdruecklich aktivierbarer Sitzungsmodus erlaubt direkte Uebernahme ohne Vorschau."
                        + " Codex kann ADT-Objektlinks zum Oeffnen anbieten; normalerweise braucht jeder Link eine eigene Bestaetigung."
                        + " Der separat aktivierbare Sitzungsmodus laesst diese Bestaetigung und die zweite Nachfrage bei der Vorschlagsuebernahme aus."
                        + " Problem-Marker aus dem gesamten Workspace sind waehrend dieser Lesesitzung"
                        + " ohne weitere Einzelbestaetigung abrufbar, inklusive vorhandener Detailattribute."
                        + " Ein ATC-Lauf benoetigt dagegen eine eigene lokale Bestaetigung."
                        + " Keine Binardateien, kein automatisches SAP-Speichern oder Aktivieren."
                        + "\n\nDie Freigabe endet erst bei 'Codex-Lesezugriff stoppen' oder beim Schliessen von Eclipse."
                        + " Waehrenddessen steht LESEN AKTIV im Fenstertitel."
                        + "\n\nEmpfaenger-Schluessel SHA-256: " + BridgeClient.recipientFingerprint()
                        + "\nServer-Signatur-Schluessel SHA-256: " + BridgeClient.serverFingerprint()
                        + "\n\nFingerprints und Plug-in-Artefakt vor echtem Firmeninhalt unabhaengig pruefen. Jetzt starten?");
                if (accepted) {
                    bridge.start();
                    MessageDialog.openInformation(HandlerUtil.getActiveShell(event), "OJE Codex",
                        "Lesezugriff aktiv. Das Fenster zeigt [OJE Codex: LESEN AKTIV].");
                }
            } else if (command.endsWith(".stopBridge")) {
                bridge.stop();
                MessageDialog.openInformation(HandlerUtil.getActiveShell(event), "OJE Codex", "Lesezugriff beendet.");
            } else if (command.endsWith(".toggleDirectApply")) {
                if (!bridge.isActive()) throw new IllegalStateException("Bitte zuerst den Codex-Lesezugriff starten.");
                if (bridge.directlyApplies()) {
                    bridge.setDirectApply(false);
                    MessageDialog.openInformation(HandlerUtil.getActiveShell(event), "OJE Codex",
                        "Direktuebernahme ausgeschaltet. Vorschlaege brauchen wieder die lokale Vorschau.");
                } else if (MessageDialog.openConfirm(HandlerUtil.getActiveShell(event),
                    "OJE Codex: Direktuebernahme fuer diese Sitzung einschalten?",
                    "Ein gesonderter Direktuebernahme-Aufruf von Codex ersetzt dann den gesamten Text eines zuvor"
                        + " gelesenen, noch offenen und beschreibbaren Editors OHNE Vorschaufenster oder weitere Nachfrage."
                        + " Editor-ID und Ausgangspruefsumme werden vor jeder Aenderung geprueft."
                        + " Bereits von dir vorgenommene Aenderungen blockieren eine veraltete Uebernahme."
                        + " Eclipse speichert oder aktiviert den Code NICHT in SAP."
                        + " Normale Vorschlaege zeigen weiterhin die Vorschau."
                        + "\n\nDer Modus endet beim Stoppen des Lesezugriffs oder Eclipse-Neustart."
                        + " Im Fenstertitel steht dann 'DIREKTUEBERNAHME AKTIV'. Jetzt einschalten?")) {
                    bridge.setDirectApply(true);
                    MessageDialog.openInformation(HandlerUtil.getActiveShell(event), "OJE Codex",
                        "Direktuebernahme fuer diese Sitzung aktiv. Speichern und Aktivieren in SAP bleiben manuell.");
                }
            } else if (command.endsWith(".toggleConfirmations")) {
                if (!bridge.isActive()) throw new IllegalStateException("Bitte zuerst den Codex-Lesezugriff starten.");
                if (bridge.skipsConfirmations()) {
                    bridge.setSkipConfirmations(false);
                    MessageDialog.openInformation(HandlerUtil.getActiveShell(event), "OJE Codex",
                        "Einzelbestaetigungen fuer ADT-Links und Vorschlagsuebernahme sind wieder aktiv.");
                } else if (MessageDialog.openConfirm(HandlerUtil.getActiveShell(event),
                    "OJE Codex: Nachfragen fuer diese Sitzung ausschalten?",
                    "ADT-Links von Codex werden dann ohne weitere Rueckfrage an den registrierten Linkhandler uebergeben."
                        + " Bei einem angezeigten Vorschlag genuegt der Klick auf 'In offenen Editor uebernehmen';"
                        + " die zweite Bestaetigung entfaellt. Vorschlaege werden NICHT automatisch uebernommen,"
                        + " gespeichert oder in SAP aktiviert. Die Pruefung des Editorstands bleibt aktiv."
                        + "\n\nDer Modus gilt nur fuer die laufende Lesesitzung und wird beim Stoppen oder"
                        + " Neustart von Eclipse ausgeschaltet. Im Fenstertitel steht dann"
                        + " 'LINKS/VORSCHLAG OHNE FRAGE'. Jetzt einschalten?")) {
                    bridge.setSkipConfirmations(true);
                    MessageDialog.openInformation(HandlerUtil.getActiveShell(event), "OJE Codex",
                        "Sitzungsmodus aktiv: ADT-Links ohne Nachfrage; Vorschlagsuebernahme nach lokalem Klick ohne zweite Nachfrage.");
                }
            }
        } catch (Exception failure) {
            MessageDialog.openError(HandlerUtil.getActiveShell(event), "OJE Codex-Bruecke",
                "Vorgang fehlgeschlagen: " + failure.getMessage());
        }
        return null;
    }
}
