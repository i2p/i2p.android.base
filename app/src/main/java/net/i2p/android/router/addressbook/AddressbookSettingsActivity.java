package net.i2p.android.router.addressbook;

import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.os.Bundle;
//import android.support.v7.app.AppCompatActivity;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
//import android.support.v7.widget.Toolbar;
import androidx.appcompat.widget.Toolbar;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import net.i2p.android.router.R;
import net.i2p.android.util.LocaleManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

public class AddressbookSettingsActivity extends AppCompatActivity {

    // Serialize reads and writes across activity recreation.
    private static final Executor IO = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private EditText editor;
    private Button saveButton;
    private AtomicFile subscriptions;
    private boolean loaded;

    private final LocaleManager localeManager = new LocaleManager();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        localeManager.onCreate(this);
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_addressbook_settings);

        // Set the action bar
        Toolbar toolbar = (Toolbar) findViewById(R.id.main_toolbar);
        setSupportActionBar(toolbar);
        getSupportActionBar().setDisplayHomeAsUpEnabled(true);

        editor = findViewById(R.id.subscriptions_content);
        saveButton = findViewById(R.id.button_save_subscriptions);
        subscriptions = new AtomicFile(new File(getFilesDir(), "addressbook/subscriptions.txt"));
        saveButton.setOnClickListener(v -> save());
        loaded = savedInstanceState != null && savedInstanceState.getBoolean("loaded");
        setEditing(loaded);
        if (!loaded)
            IO.execute(this::load);
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        // Android restores the EditText, including any unsaved changes.
        state.putBoolean("loaded", loaded);
    }

    private void setEditing(boolean enabled) {
        editor.setEnabled(enabled);
        saveButton.setEnabled(enabled);
    }

    private void load() {
        try {
            String text = new String(subscriptions.readFully(), StandardCharsets.UTF_8);
            main.post(() -> {
                if (isDestroyed() || isFinishing()) return;
                editor.setText(text);
                loaded = true;
                setEditing(true);
            });
        } catch (IOException e) {
            main.post(() -> {
                if (!isDestroyed() && !isFinishing())
                    Toast.makeText(this, R.string.subscriptions_read_failed, Toast.LENGTH_LONG).show();
            });
        }
    }

    private void save() {
        String text = editor.getText().toString();
        saveButton.setEnabled(false);
        IO.execute(() -> {
            boolean success = write(subscriptions, text);
            main.post(() -> {
                if (isDestroyed() || isFinishing()) return;
                saveButton.setEnabled(true);
                Toast.makeText(this, success ? R.string.subscriptions_saved :
                        R.string.subscriptions_write_failed, Toast.LENGTH_SHORT).show();
            });
        });
    }

    static boolean write(AtomicFile file, String text) {
        FileOutputStream stream = null;
        try {
            stream = file.startWrite();
            stream.write(text.getBytes(StandardCharsets.UTF_8));
            stream.getFD().sync();
            file.finishWrite(stream);
            return true;
        } catch (IOException e) {
            if (stream != null)
                file.failWrite(stream);
            return false;
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        localeManager.onResume(this);
    }
}
