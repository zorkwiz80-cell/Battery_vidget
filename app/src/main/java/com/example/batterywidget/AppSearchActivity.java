package com.example.batterywidget;

import android.app.Activity;
import android.app.SearchManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Поиск по установленным приложениям: нажали на строку виджета, нашли, запустили. */
public class AppSearchActivity extends Activity {
    private static final class Entry {
        String label;
        String pkg;
        Intent launch;
        Drawable icon;
    }

    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private String query = "";
    private BaseAdapter adapter;

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(8));

        final EditText input = new EditText(this);
        input.setHint("Название приложения или запрос");
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_GO);
        root.addView(input, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        ListView list = new ListView(this);
        adapter = new BaseAdapter() {
            @Override public int getCount() { return shown.size() + (query.isEmpty() ? 0 : 1); }
            @Override public Object getItem(int i) { return null; }
            @Override public long getItemId(int i) { return i; }

            @Override
            public View getView(int i, View old, ViewGroup parent) {
                LinearLayout row = new LinearLayout(AppSearchActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(4), dp(8), dp(4), dp(8));
                ImageView icon = new ImageView(AppSearchActivity.this);
                row.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
                TextView t = new TextView(AppSearchActivity.this);
                t.setTextSize(16);
                t.setPadding(dp(14), 0, 0, 0);
                t.setSingleLine(true);
                row.addView(t);
                if (i < shown.size()) {
                    Entry e = shown.get(i);
                    icon.setImageDrawable(e.icon);
                    t.setText(e.label);
                } else {
                    icon.setImageResource(R.drawable.ic_search);
                    t.setText("Искать в интернете: " + query);
                }
                return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p, v, pos, id) -> open(pos));
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT;
        lp.height = Math.round(getResources().getDisplayMetrics().heightPixels * 0.8f);
        getWindow().setAttributes(lp);

        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b2, int c) { }
            @Override public void afterTextChanged(Editable s) {
                query = s.toString().trim();
                filter();
            }
        });
        input.setOnEditorActionListener((v, action, ev) -> {
            if (!query.isEmpty() || !shown.isEmpty()) open(0);
            return true;
        });

        new Thread(() -> {
            PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<Entry> found = new ArrayList<>();
            for (ResolveInfo r : pm.queryIntentActivities(main, 0)) {
                Entry e = new Entry();
                e.label = String.valueOf(r.loadLabel(pm));
                e.pkg = r.activityInfo.packageName;
                e.icon = r.loadIcon(pm);
                e.launch = pm.getLaunchIntentForPackage(e.pkg);
                if (e.launch != null) found.add(e);
            }
            Collections.sort(found, (x, y) -> x.label.compareToIgnoreCase(y.label));
            runOnUiThread(() -> {
                all.addAll(found);
                filter();
            });
        }).start();
    }

    private void filter() {
        shown.clear();
        String q = query.toLowerCase(Locale.getDefault());
        for (Entry e : all) {
            if (q.isEmpty() || e.label.toLowerCase(Locale.getDefault()).contains(q)) shown.add(e);
        }
        adapter.notifyDataSetChanged();
    }

    private void open(int pos) {
        try {
            if (pos < shown.size()) {
                startActivity(shown.get(pos).launch);
            } else {
                try {
                    startActivity(new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, query)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) {
                    startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("https://www.google.com/search?q=" + Uri.encode(query))));
                }
            }
        } catch (Exception ignored) {
            // приложение не удалось открыть
        }
        finish();
    }
}
