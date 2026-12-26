package af.shizuku.manager.utils;

import android.text.TextUtils;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

public class InputValidationUtils {

    private static final List<String> VALID_SPOOF_TARGETS = Arrays.asList(
        "auto",
        "pixel_10_pro_xl",
        "pixel_9_pro_xl",
        "pixel_8_pro",
        "s25_ultra",
        "s24_ultra",
        "s23_ultra",
        "s22_ultra",
        "oneplus_13",
        "oneplus_12",
        "nothing_phone_3",
        "nothing_phone_2",
        "xiaomi_15_pro",
        "xiaomi_14_ultra",
        "oppo_find_x8_ultra",
        "tcl_50_pro"
    );

    private static final List<String> VALID_DNS_MODES = Arrays.asList(
        "off",
        "opportunistic",
        "hostname"
    );

    private static final Pattern HOSTNAME_PATTERN = Pattern.compile(
        "^([a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?\\.)+[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?$"
    );

    private static final Pattern SIMPLE_HOSTNAME_PATTERN = Pattern.compile(
        "^[a-zA-Z0-9]([a-zA-Z0-9\\-]{0,61}[a-zA-Z0-9])?$"
    );

    private InputValidationUtils() {

    }

    public static boolean isValidSpoofTarget(String target) {
        if (TextUtils.isEmpty(target)) {
            return false;
        }
        return VALID_SPOOF_TARGETS.contains(target);
    }

    public static List<String> getValidSpoofTargets() {
        return VALID_SPOOF_TARGETS;
    }

    public static boolean isValidDnsMode(String mode) {
        if (TextUtils.isEmpty(mode)) {
            return false;
        }
        return VALID_DNS_MODES.contains(mode.toLowerCase());
    }

    public static boolean isValidHostname(String hostname) {
        if (TextUtils.isEmpty(hostname)) {
            return false;
        }

        if (hostname.length() > 253) {
            return false;
        }

        if (!hostname.contains(".")) {
            return SIMPLE_HOSTNAME_PATTERN.matcher(hostname).matches();
        }

        return HOSTNAME_PATTERN.matcher(hostname).matches();
    }

    public static String sanitizeHostname(String hostname) {
        if (TextUtils.isEmpty(hostname)) {
            return null;
        }

        return hostname.replaceAll("[^a-zA-Z0-9.\\-]", "");
    }

    public static String validateAndSanitizeHostname(String hostname) {
        String sanitized = sanitizeHostname(hostname);
        if (TextUtils.isEmpty(sanitized) || !isValidHostname(sanitized)) {
            return null;
        }
        return sanitized;
    }
}
