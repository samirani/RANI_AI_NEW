package com.rani.ai;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;

/**
 * Reads Android's system-validated internet state without making a network request.
 * This is only a preflight hint; individual search providers may still be unavailable.
 */
public final class InternetConnectionStatus {
    private InternetConnectionStatus() {}

    public static boolean isValidatedInternet(Context context) {
        if (context == null) return false;
        try {
            ConnectivityManager manager = (ConnectivityManager)
                    context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) return false;
            Network activeNetwork = manager.getActiveNetwork();
            if (activeNetwork == null) return false;
            NetworkCapabilities capabilities = manager.getNetworkCapabilities(activeNetwork);
            if (capabilities == null) return false;
            return hasValidatedInternet(
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET),
                    capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED));
        } catch (SecurityException | RuntimeException error) {
            return false;
        }
    }

    static boolean hasValidatedInternet(boolean hasInternetCapability, boolean validated) {
        return hasInternetCapability && validated;
    }
}
