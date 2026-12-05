package oto.lastfm;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public final class Settings {
    private Settings() {}

    public static void add(LinearLayout parent) {
        Button row = new Button(parent.getContext(), null, android.R.attr.borderlessButtonStyle);
        row.setText("Last.fm");
        row.setAllCaps(false);
        row.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        row.setOnClickListener(v -> show(parent.getContext()));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private static void show(Context context) {
        LastFm manager = LastFm.get(context);
        LastFm.Account active = manager.account;
        LinearLayout form = form(context);
        TextView summary = new TextView(context);
        summary.setText(active.linked() ? "Account collegato · " + active.user : "Collega un account Last.fm");
        form.addView(summary);
        Switch enabled = new Switch(context);
        enabled.setText("Scrobbling");
        enabled.setEnabled(active.linked());
        enabled.setChecked(active.enabled);
        form.addView(enabled);
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle("Last.fm").setView(form)
                .setPositiveButton("Chiudi", null).create();
        Button link = new Button(context);
        link.setText(active.linked() ? "Cambia account" : "Collega account");
        link.setOnClickListener(view -> {
            dialog.dismiss();
            connect(context, manager);
        });
        form.addView(link);
        enabled.setOnCheckedChangeListener((button, checked) -> manager.database.execute(() -> {
            LastFm.Account current = manager.account;
            if (!current.linked() || !current.id().equals(active.id())) return;
            try {
                manager.save(new LastFm.Account(current.apiKey, current.secret, current.user, current.session, checked));
            } catch (Exception ignored) {
                button.post(() -> {
                    dialog.dismiss();
                    message(context, "Impossibile salvare l’impostazione Last.fm.");
                });
            }
        }));
        if (active.linked()) {
            Button unlink = new Button(context);
            unlink.setText("Scollega");
            unlink.setOnClickListener(view -> manager.database.execute(() -> {
                LastFm.Account current = manager.account;
                if (!current.id().equals(active.id())) return;
                try {
                    manager.save(new LastFm.Account(current.apiKey, current.secret, "", "", false));
                    view.post(() -> {
                        dialog.dismiss();
                        show(context);
                    });
                } catch (Exception ignored) {
                    view.post(() -> message(context, "Impossibile scollegare l’account Last.fm."));
                }
            }));
            form.addView(unlink);
        }
        dialog.show();
    }

    private static void connect(Context context, LastFm manager) {
        LinearLayout form = form(context);
        LastFm.Account before = manager.account;
        EditText key = credential(form, "Chiave API");
        EditText secret = credential(form, "Segreto condiviso");
        key.setText(before.apiKey);
        secret.setText(before.secret);
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle("Collega Last.fm").setView(form)
                .setNegativeButton("Annulla", null).setPositiveButton("Autorizza nel browser", null).show();
        Button authorize = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        authorize.setOnClickListener(view -> {
            String apiKey = key.getText().toString().trim();
            String sharedSecret = secret.getText().toString().trim();
            if (!apiKey.matches("[a-fA-F0-9]{32}") || !sharedSecret.matches("[a-fA-F0-9]{32}")) {
                message(context, "Inserisci chiave e segreto della tua applicazione API Last.fm.");
                return;
            }
            authorize.setEnabled(false);
            LastFm.Account credentials = new LastFm.Account(apiKey, sharedSecret, "", "", false);
            manager.network.execute(() -> {
                try {
                    String token = credentials.client().token();
                    authorize.post(() -> {
                        if (!dialog.isShowing()) return;
                        Uri url = Uri.parse("https://www.last.fm/api/auth/").buildUpon()
                                .appendQueryParameter("api_key", apiKey).appendQueryParameter("token", token).build();
                        try {
                            context.startActivity(new Intent(Intent.ACTION_VIEW, url));
                            dialog.dismiss();
                            finish(context, manager, before, credentials, token);
                        } catch (RuntimeException ignored) {
                            authorize.setEnabled(true);
                            message(context, "Impossibile aprire il browser.");
                        }
                    });
                } catch (Exception ignored) {
                    authorize.post(() -> {
                        authorize.setEnabled(true);
                        if (dialog.isShowing()) message(context, "Last.fm non ha rilasciato un token. Verifica rete e credenziali.");
                    });
                }
            });
        });
    }

    private static void finish(Context context, LastFm manager, LastFm.Account before,
                               LastFm.Account credentials, String token) {
        AlertDialog dialog = new AlertDialog.Builder(context).setTitle("Completa il collegamento")
                .setMessage("Autorizza l’app nel browser, poi torna in Oto Music e conferma.")
                .setNegativeButton("Annulla", null).setPositiveButton("Conferma collegamento", null).show();
        Button confirm = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        confirm.setOnClickListener(view -> {
            confirm.setEnabled(false);
            manager.network.execute(() -> {
                try {
                    LastFmClient.Session session = credentials.client().session(token);
                    manager.database.execute(() -> {
                        try {
                            if (manager.account != before) throw new IllegalStateException("Account changed");
                            boolean keepEnabled = before.enabled && session.name.equalsIgnoreCase(before.user)
                                    && credentials.apiKey.equalsIgnoreCase(before.apiKey);
                            manager.save(new LastFm.Account(credentials.apiKey, credentials.secret,
                                    session.name, session.key, keepEnabled));
                            confirm.post(() -> {
                                if (dialog.isShowing()) {
                                    dialog.dismiss();
                                    show(context);
                                }
                            });
                        } catch (Exception ignored) {
                            confirm.post(() -> {
                                dialog.dismiss();
                                message(context, "Impossibile salvare l’account. Avvia un nuovo collegamento.");
                            });
                        }
                    });
                } catch (Exception ignored) {
                    confirm.post(() -> {
                        confirm.setEnabled(true);
                        if (dialog.isShowing()) message(context, "Sessione non ottenuta. Completa l’autorizzazione nel browser e riprova.");
                    });
                }
            });
        });
    }

    private static LinearLayout form(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * context.getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding / 2, padding, 0);
        return layout;
    }

    private static EditText credential(LinearLayout form, String label) {
        EditText value = new EditText(form.getContext());
        value.setHint(label);
        value.setSingleLine(true);
        value.setSaveEnabled(false);
        value.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        value.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form.addView(value);
        return value;
    }

    private static void message(Context context, String text) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show();
    }
}
