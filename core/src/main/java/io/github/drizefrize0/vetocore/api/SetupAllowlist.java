package io.github.drizefrize0.vetocore.api;

import java.util.regex.Pattern;

/**
 * The only console commands POST /api/setup may run: hub setup and maintenance, so an admin on the server
 * machine (with the API token) can paste patches and rebuild the hub without RCON. Nothing that gives items,
 * ranks, money or ops. Unit tested.
 */
public final class SetupAllowlist {

    private static final Pattern ALLOWED = Pattern.compile(
            "vetosetup patch (list|[a-z0-9-]{1,40}( confirm)?)"
                    + "|vetosetup hub -?\\d{1,8} -?\\d{1,4} -?\\d{1,8}"
                    + "|vetosetup blend( confirm)?"
                    + "|vetosetup fireworks"
                    + "|showcase (reload|info)"
                    + "|hubportal list"
                    + "|music reload");

    private SetupAllowlist() {
    }

    public static boolean allowed(String command) {
        return command != null && command.length() <= 120 && ALLOWED.matcher(command.trim()).matches();
    }
}
