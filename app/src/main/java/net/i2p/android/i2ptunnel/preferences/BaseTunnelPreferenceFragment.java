package net.i2p.android.i2ptunnel.preferences;

import android.os.Build;
import android.os.Bundle;
//import android.support.v7.preference.Preference;
import androidx.preference.Preference;
//import android.support.v7.preference.PreferenceGroup;
import androidx.preference.PreferenceGroup;
//import android.support.v7.preference.PreferenceScreen;
import androidx.preference.PreferenceScreen;
import android.widget.Toast;

import net.i2p.android.i2ptunnel.util.SaveTunnelTask;
import net.i2p.android.i2ptunnel.util.TunnelUtil;
import net.i2p.android.preferences.util.CustomPreferenceFragment;
import net.i2p.android.router.R;
import net.i2p.android.router.util.Util;
import net.i2p.i2ptunnel.TunnelControllerGroup;
import net.i2p.i2ptunnel.ui.TunnelConfig;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;

public abstract class BaseTunnelPreferenceFragment extends CustomPreferenceFragment {
    protected static final String ARG_TUNNEL_ID = "tunnelId";

    protected TunnelControllerGroup mGroup;
    protected int mTunnelId;

    @Override
    public void onCreatePreferences(Bundle paramBundle, String s) {
        String error;
        try {
            mGroup = TunnelControllerGroup.getInstance();
            error = mGroup == null ? getResources().getString(R.string.i2ptunnel_not_initialized) : null;
        } catch (IllegalArgumentException iae) {
            mGroup = null;
            error = iae.toString();
        }

        if (mGroup == null) {
            Toast.makeText(getActivity().getApplicationContext(),
                    error, Toast.LENGTH_LONG).show();
            getActivity().finish();
        } else {
            mTunnelId = getArguments() == null ? -1 : getArguments().getInt(ARG_TUNNEL_ID, -1);
            try {
                if (mTunnelId < 0)
                    throw new IllegalArgumentException("Missing tunnel ID");
                TunnelUtil.writeTunnelToPreferences(getActivity(), mGroup, mTunnelId);
            } catch (IllegalArgumentException e) {
                mGroup = null;
                Toast.makeText(requireContext(), R.string.i2ptunnel_no_tunnel_details, Toast.LENGTH_LONG).show();
                requireActivity().finish();
                return;
            }
            // https://stackoverflow.com/questions/17880437/which-settings-file-does-preferencefragment-read-write
            getPreferenceManager().setSharedPreferencesName(TunnelUtil.getPreferencesFilename(mTunnelId));
            try {
                net.i2p.i2ptunnel.TunnelController controller = TunnelUtil.getController(mGroup, mTunnelId);
                if (controller == null)
                    throw new IllegalArgumentException(getString(R.string.i2ptunnel_no_tunnel_details));
                loadPreferences(controller.getType());
            } catch (IllegalArgumentException iae) {
                mGroup = null;
                Toast.makeText(getActivity().getApplicationContext(),
                        iae.toString(), Toast.LENGTH_LONG).show();
                getActivity().finish();
            }
        }
    }

    @Override
    public void onPause() {
        super.onPause();

        // Pre-Honeycomb: onPause() is the last method guaranteed to be called.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.HONEYCOMB)
            saveTunnel();
    }

    @Override
    public void onStop() {
        super.onStop();

        // Honeycomb and above: onStop() is the last method guaranteed to be called.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB)
            saveTunnel();
    }

    private void saveTunnel() {
        if (TunnelUtil.getController(mGroup, mTunnelId) != null) {
            TunnelConfig cfg = TunnelUtil.createConfigFromPreferences(getActivity(), mGroup, mTunnelId);
            SaveTunnelTask task = new SaveTunnelTask(mGroup, mTunnelId, cfg);
            try {
                // TODO: There used to be a possible ANR here, because the underlying I2P code
                // checks if the session is open as part of updating its config. We may need to save
                // completely asynchronously (and ensure we do actually save before the app closes).
                task.execute().get(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Util.e("Interrupted while saving tunnel config", e);
            } catch (ExecutionException e) {
                Util.e("Error while saving tunnel config", e);
            } catch (CancellationException e) {
                Util.e("Cancelled while saving tunnel config", e);
            } catch (TimeoutException e) {
                Util.e("Timed out while savomg tunnel config", e);
            }
        }
    }

    protected abstract void loadPreferences(String type);

    /**
     * http://stackoverflow.com/a/20806812
     *
     * @param id        the Preferences XML to load
     * @param newParent the parent PreferenceGroup to add the new Preferences to.
     */
    protected void addPreferencesFromResource(int id, PreferenceGroup newParent) {
        PreferenceScreen screen = getPreferenceScreen();
        int last = screen.getPreferenceCount();
        addPreferencesFromResource(id);
        while (screen.getPreferenceCount() > last) {
            Preference p = screen.getPreference(last);
            screen.removePreference(p); // decreases the preference count
            newParent.addPreference(p);
        }
    }
}
