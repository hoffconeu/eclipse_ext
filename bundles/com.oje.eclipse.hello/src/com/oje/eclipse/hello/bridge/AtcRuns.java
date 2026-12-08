package com.oje.eclipse.hello.bridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IMarker;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IConfigurationElement;
import org.eclipse.core.runtime.Platform;
import org.eclipse.core.runtime.jobs.IJobChangeEvent;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.core.runtime.jobs.JobChangeAdapter;
import org.eclipse.debug.ui.ILaunchShortcut;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.widgets.Display;
import org.eclipse.ui.IEditorPart;
import org.eclipse.ui.IFileEditorInput;

/** Session-local ATC launcher and observable Eclipse-job/marker state. */
final class AtcRuns {
    private Run run;

    synchronized void clear() {
        if (run != null) Job.getJobManager().removeJobChangeListener(run.listener);
        run = null;
    }

    synchronized String start(IEditorPart editor) {
        if (run != null && !List.of("job_finished", "job_failed", "launch_failed", "unknown")
            .contains(run.state())) return "atc_run_already_active";
        if (!(editor.getEditorInput() instanceof IFileEditorInput input)
            || !input.getFile().getFullPath().toString().contains("/.adt/")) return "not_an_adt_editor";
        if (editor.isDirty()) return "unsaved_editor";
        IConfigurationElement shortcut = findShortcut();
        if (shortcut == null) return "atc_shortcut_unavailable";
        if (!MessageDialog.openConfirm(Display.getDefault().getActiveShell(), "ATC-Lauf starten?",
            "ATC fuer " + editor.getTitle() + " im SAP-System starten? "
                + "Es wird der vorhandene ADT-Befehl 'Run As / ABAP Test Cockpit' verwendet. "
                + "Der Lauf kann im SAP-System Zeit und Ressourcen benoetigen.")) return "denied";
        if (!BridgeClient.get().isActive()) return "session_stopped";
        clear();
        Run next = new Run(input.getFile());
        Job.getJobManager().addJobChangeListener(next.listener);
        run = next;
        try {
            Object executable = shortcut.createExecutableExtension("class");
            if (!(executable instanceof ILaunchShortcut launcher)) {
                clear(); return "atc_shortcut_invalid";
            }
            Display.getDefault().asyncExec(() -> {
                synchronized (AtcRuns.this) {
                    if (run != next) return;
                }
                try { launcher.launch(editor, "run"); }
                catch (RuntimeException failure) { synchronized (next) { next.launchFailed = true; } }
            });
            return next.id;
        } catch (CoreException | RuntimeException failure) {
            clear(); return "atc_launch_failed";
        }
    }

    synchronized String status(String id) {
        if (run == null || !run.id.equals(id)) return null;
        return run.state();
    }

    synchronized List<IMarker> markers(String id) throws CoreException {
        if (run == null || !run.id.equals(id)) return null;
        List<IMarker> found = new ArrayList<>();
        String scope = run.file.getParent().getFullPath().toString() + "/";
        for (IMarker marker : ResourcesPlugin.getWorkspace().getRoot()
            .findMarkers(IMarker.PROBLEM, true, IResource.DEPTH_INFINITE)) {
            if (marker.getResource().getFullPath().toString().startsWith(scope)) found.add(marker);
        }
        return found;
    }

    private static IConfigurationElement findShortcut() {
        IConfigurationElement match = null;
        for (IConfigurationElement element : Platform.getExtensionRegistry()
            .getConfigurationElementsFor("org.eclipse.debug.ui.launchShortcuts")) {
            if (!"shortcut".equals(element.getName())) continue;
            String label = element.getAttribute("label");
            if (label == null) continue;
            String lower = label.toLowerCase(Locale.ROOT);
            if (!lower.contains("abap test cockpit") && !lower.matches(".*\\batc\\b.*")) continue;
            if (match != null) return null; // Never guess between two run modes.
            match = element;
        }
        return match;
    }

    private static boolean isAtcJob(IJobChangeEvent event) {
        String name = event.getJob().getName().toLowerCase(Locale.ROOT);
        return name.contains("atc") || name.contains("abap test cockpit");
    }

    private static final class Run {
        final String id = UUID.randomUUID().toString();
        final IFile file;
        final long started = System.currentTimeMillis();
        int scheduled;
        int finished;
        long lastFinished;
        boolean failed;
        boolean launchFailed;
        final JobChangeAdapter listener = new JobChangeAdapter() {
            @Override public void scheduled(IJobChangeEvent event) {
                if (!isAtcJob(event)) return;
                synchronized (Run.this) { scheduled++; }
            }
            @Override public void done(IJobChangeEvent event) {
                if (!isAtcJob(event)) return;
                synchronized (Run.this) {
                    finished++;
                    lastFinished = System.currentTimeMillis();
                    if (!event.getResult().isOK()) failed = true;
                }
            }
        };

        Run(IFile file) { this.file = file; }

        synchronized String state() {
            if (launchFailed) return "launch_failed";
            if (failed) return "job_failed";
            if (scheduled > 0 && finished >= scheduled
                && System.currentTimeMillis() - lastFinished >= 5000) return "job_finished";
            if (scheduled > 0) return "running";
            return System.currentTimeMillis() - started > 20000 ? "unknown" : "starting";
        }
    }
}
