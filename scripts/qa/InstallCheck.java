package qa;

import java.io.File;
import java.util.prefs.Preferences;
import javax.swing.SwingUtilities;
import org.netbeans.api.autoupdate.OperationContainer;
import org.netbeans.api.autoupdate.UpdateManager;
import org.netbeans.api.autoupdate.UpdateUnitProviderFactory;
import org.openide.windows.WindowManager;

/** Only for a disposable userdir. Never installed as part of the NBM. */
public final class InstallCheck {
    private static final String MODULE = "org.gephi.plugins.text2gephi";
    private static final String NAME = "Gephi Assistant";

    public static String run() throws Exception {
        String mode = System.getProperty("qa.mode");
        String expected = System.getProperty("qa.version");
        if (mode.equals("fresh") || mode.equals("updated")) {
            var installed = UpdateManager.getDefault().getUpdateUnits(UpdateManager.TYPE.MODULE).stream()
                    .filter(u -> u.getInstalled() != null)
                    .filter(u -> MODULE.equals(u.getCodeName()) || NAME.equals(u.getInstalled().getDisplayName()))
                    .toList();
            if (installed.size() != 1 || !MODULE.equals(installed.get(0).getCodeName())) {
                throw new AssertionError("Expected one assistant with the original module identity");
            }
            var plugin = installed.get(0).getInstalled();
            if (!expected.equals(plugin.getSpecificationVersion()) || !NAME.equals(plugin.getDisplayName())) {
                throw new AssertionError("Incorrect version or display name after restart");
            }
            SwingUtilities.invokeAndWait(() -> {
                var panel = WindowManager.getDefault().findTopComponent("AssistantTopComponent");
                if (panel == null || !NAME.equals(panel.getName())) throw new AssertionError("Wrong dock name");
                panel.open();
                panel.requestActive();
                if (!panel.isOpened()) throw new AssertionError("Assistant did not open");
                if (mode.equals("updated")) {
                    try {
                        var guide = panel.getComponent(0);
                        var url = guide.getClass().getDeclaredField("serviceUrl");
                        url.setAccessible(true);
                        if (!"".equals(url.get(guide))) throw new AssertionError("Offline setting was lost");
                    } catch (ReflectiveOperationException e) {
                        throw new AssertionError(e);
                    }
                }
            });
            return "PASS " + mode + " restart, one Gephi Assistant " + expected
                    + (mode.equals("updated") ? ", offline preference preserved" : "");
        }
        var file = new File(System.getProperty("qa.file"));
        var provider = UpdateUnitProviderFactory.getDefault().create("local-test", file);
        var unit = provider.getUpdateUnits(UpdateManager.TYPE.MODULE).stream()
                .filter(u -> MODULE.equals(u.getCodeName())).findFirst().orElseThrow();
        var element = unit.getAvailableUpdates().get(0);
        if (!expected.equals(element.getSpecificationVersion())) throw new AssertionError("Wrong input NBM");
        boolean update = mode.equals("upgrade");
        if (update != (unit.getInstalled() != null)) throw new AssertionError("Unexpected install or upgrade");
        if (update) {
            if (!"0.2.1".equals(unit.getInstalled().getSpecificationVersion())) throw new AssertionError("Wrong baseline");
            var prefs = Preferences.userRoot().node("org/gephi/plugins/text2gephi/firststeps");
            prefs.put("serviceUrl", "");
            prefs.flush();
        }
        var operation = update ? OperationContainer.createForUpdate() : OperationContainer.createForInstall();
        var info = operation.add(unit, element);
        if (!info.getBrokenDependencies().isEmpty() || !info.getRequiredElements().isEmpty()
                || !operation.listInvalid().isEmpty()) throw new AssertionError("Unexpected module dependencies");
        var support = operation.getSupport();
        var validator = support.doDownload(null, Boolean.FALSE, true);
        var installer = support.doValidate(validator, null);
        var restart = support.doInstall(installer, null);
        if (restart != null) support.doRestartLater(restart);
        return "PASS " + mode + " " + element.getDisplayName() + " " + expected;
    }
}
