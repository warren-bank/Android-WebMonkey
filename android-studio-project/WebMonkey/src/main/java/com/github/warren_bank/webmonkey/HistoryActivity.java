package com.github.warren_bank.webmonkey;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import at.pardus.android.webview.gm.demo.WebViewGmImpl;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class HistoryActivity extends AppCompatActivity {

    private HistoryStore historyStore;
    private ListView historyList;
    private HistoryAdapter historyAdapter;

    private static final SimpleDateFormat DATE_FORMAT = new SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault());

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        historyStore = new HistoryStore(this);
        historyList = findViewById(R.id.history_list);

        Button clearButton = findViewById(R.id.btn_clear_history);
        clearButton.setOnClickListener(v -> {
            new AlertDialog.Builder(HistoryActivity.this)
                .setTitle(R.string.clear_history_title)
                .setMessage(R.string.clear_history_message)
                .setPositiveButton(R.string.clear_history_confirm, (dialog, which) -> {
                    historyStore.clearHistory();
                    refreshHistory();
                    Toast.makeText(HistoryActivity.this, R.string.history_cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        });

        refreshHistory();

        historyList.setOnItemClickListener((parent, view, position, id) -> {
            HistoryStore.HistoryItem item = historyAdapter.getItem(position);
            if (item != null) {
                Intent result = new Intent();
                result.putExtra(WebViewGmImpl.EXTRA_OPEN_URL, item.url);
                setResult(RESULT_OK, result);
                finish();
            }
        });
    }

    private void refreshHistory() {
        List<HistoryStore.HistoryItem> history = historyStore.getAllHistory();
        if (historyAdapter == null) {
            historyAdapter = new HistoryAdapter(this, history);
            historyList.setAdapter(historyAdapter);
        } else {
            historyAdapter.clear();
            historyAdapter.addAll(history);
            historyAdapter.notifyDataSetChanged();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (historyStore != null) {
            historyStore.close();
        }
    }

    private static class HistoryAdapter extends ArrayAdapter<HistoryStore.HistoryItem> {

        public HistoryAdapter(@NonNull HistoryActivity context, List<HistoryStore.HistoryItem> items) {
            super(context, R.layout.item_history, items);
        }

        @NonNull
        @Override
        public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_history, parent, false);
            }

            HistoryStore.HistoryItem item = getItem(position);
            if (item == null) return convertView;

            TextView titleView = convertView.findViewById(R.id.history_title);
            TextView urlView = convertView.findViewById(R.id.history_url);
            TextView dateView = convertView.findViewById(R.id.history_date);

            titleView.setText(item.title != null ? item.title : item.url);
            urlView.setText(item.url);
            dateView.setText(DATE_FORMAT.format(new Date(item.visited)));

            return convertView;
        }
    }
}
