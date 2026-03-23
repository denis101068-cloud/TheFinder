package com.durov.thefinder.ui;

import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import com.durov.thefinder.R;
import com.durov.thefinder.data.BankRepository;
import com.durov.thefinder.model.BankCard;
import com.durov.thefinder.model.Transaction;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class HistoryFragment extends Fragment {

    private BankRepository repo;
    private List<Transaction> allTx = new ArrayList<>();
    private List<Transaction> filteredTx = new ArrayList<>();
    private ArrayAdapter<Transaction> adapter;
    private List<BankCard> cards = new ArrayList<>();
    private BarChart barChart;
    private ListView listView;

    private String currentFilter = "ALL"; // ALL, INCOME, OUTCOME
    private boolean showChart = false;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_history, container, false);
        repo = BankRepository.getInstance(requireContext());

        listView = view.findViewById(R.id.lvHistory);
        barChart = view.findViewById(R.id.barChart);

        TextView filterAll     = view.findViewById(R.id.filterAll);
        TextView filterIncome  = view.findViewById(R.id.filterIncome);
        TextView filterOutcome = view.findViewById(R.id.filterOutcome);
        TextView tabList       = view.findViewById(R.id.tabList);
        TextView tabChart      = view.findViewById(R.id.tabChart);

        adapter = new ArrayAdapter<Transaction>(requireContext(), R.layout.item_transaction, filteredTx) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                if (convertView == null)
                    convertView = LayoutInflater.from(getContext())
                        .inflate(R.layout.item_transaction, parent, false);
                Transaction tx = getItem(position);
                if (tx == null) return convertView;

                ((TextView) convertView.findViewById(R.id.tvTxTitle)).setText(tx.getTitle());
                ((TextView) convertView.findViewById(R.id.tvTxDate)).setText(tx.getDate());

                TextView tvIcon   = convertView.findViewById(R.id.tvTxIcon);
                TextView tvAmount = convertView.findViewById(R.id.tvTxAmount);

                // Иконка категории с цветом
                tvIcon.setText(tx.getCategory().icon);
                tvIcon.getBackground().setTint(tx.getCategory().color & 0x33FFFFFF | 0x22000000);

                if (tx.getType() == Transaction.Type.INCOME) {
                    tvAmount.setText(String.format(Locale.ROOT, "+%.2f ₽", tx.getAmount()));
                    tvAmount.setTextColor(getResources().getColor(R.color.green_positive, null));
                } else {
                    tvAmount.setText(String.format(Locale.ROOT, "-%.2f ₽", tx.getAmount()));
                    tvAmount.setTextColor(getResources().getColor(R.color.red_negative, null));
                }
                return convertView;
            }
        };
        listView.setAdapter(adapter);

        listView.setOnItemClickListener((parent, v, position, id) ->
            showTxDetails(filteredTx.get(position)));

        // Фильтры
        filterAll.setOnClickListener(v -> {
            currentFilter = "ALL";
            setFilterActive(filterAll, filterIncome, filterOutcome);
            applyFilter();
        });
        filterIncome.setOnClickListener(v -> {
            currentFilter = "INCOME";
            setFilterActive(filterIncome, filterAll, filterOutcome);
            applyFilter();
        });
        filterOutcome.setOnClickListener(v -> {
            currentFilter = "OUTCOME";
            setFilterActive(filterOutcome, filterAll, filterIncome);
            applyFilter();
        });

        // Переключение список/график
        tabList.setOnClickListener(v -> {
            showChart = false;
            listView.setVisibility(View.VISIBLE);
            barChart.setVisibility(View.GONE);
            setFilterActive(tabList, tabChart);
        });
        tabChart.setOnClickListener(v -> {
            showChart = true;
            listView.setVisibility(View.GONE);
            barChart.setVisibility(View.VISIBLE);
            setFilterActive(tabChart, tabList);
            updateChart();
        });

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        allTx.clear();
        filteredTx.clear();
        repo.getTransactions((transactions, err) -> {
            if (err != null) { Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show(); return; }
            if (transactions != null) allTx.addAll(transactions);
            applyFilter();
            if (showChart) updateChart();
        });
        repo.getCards((c, e) -> { if (c != null) { cards.clear(); cards.addAll(c); } });
    }

    private void applyFilter() {
        filteredTx.clear();
        for (Transaction tx : allTx) {
            if (currentFilter.equals("ALL")) filteredTx.add(tx);
            else if (currentFilter.equals("INCOME") && tx.getType() == Transaction.Type.INCOME) filteredTx.add(tx);
            else if (currentFilter.equals("OUTCOME") && tx.getType() == Transaction.Type.OUTCOME) filteredTx.add(tx);
        }
        adapter.notifyDataSetChanged();
    }

    private void updateChart() {
        // Группируем расходы по последним 7 дням
        SimpleDateFormat sdf = new SimpleDateFormat("dd.MM", Locale.ROOT);
        Map<String, Float> dayMap = new LinkedHashMap<>();
        Calendar cal = Calendar.getInstance();
        for (int i = 6; i >= 0; i--) {
            Calendar day = (Calendar) cal.clone();
            day.add(Calendar.DAY_OF_YEAR, -i);
            dayMap.put(sdf.format(day.getTime()), 0f);
        }

        for (Transaction tx : allTx) {
            if (tx.getType() != Transaction.Type.OUTCOME) continue;
            String day = tx.getDate().length() >= 5 ? tx.getDate().substring(8, 10) + "." + tx.getDate().substring(5, 7) : "";
            if (dayMap.containsKey(day)) dayMap.put(day, dayMap.get(day) + (float) tx.getAmount());
        }

        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>(dayMap.keySet());
        for (int i = 0; i < labels.size(); i++)
            entries.add(new BarEntry(i, dayMap.get(labels.get(i))));

        BarDataSet dataSet = new BarDataSet(entries, "Расходы ₽");
        dataSet.setColor(0xFF5B8DEF);
        dataSet.setValueTextColor(Color.WHITE);
        dataSet.setValueTextSize(10f);

        BarData data = new BarData(dataSet);
        data.setBarWidth(0.6f);
        barChart.setData(data);
        barChart.setBackgroundColor(Color.TRANSPARENT);
        barChart.getDescription().setEnabled(false);
        barChart.getLegend().setEnabled(false);
        barChart.setDrawGridBackground(false);
        barChart.getAxisLeft().setTextColor(Color.GRAY);
        barChart.getAxisLeft().setGridColor(0x22FFFFFF);
        barChart.getAxisRight().setEnabled(false);
        barChart.getXAxis().setPosition(XAxis.XAxisPosition.BOTTOM);
        barChart.getXAxis().setTextColor(Color.GRAY);
        barChart.getXAxis().setGridColor(Color.TRANSPARENT);
        barChart.getXAxis().setValueFormatter(new IndexAxisValueFormatter(labels));
        barChart.getXAxis().setGranularity(1f);
        barChart.animateY(500);
        barChart.invalidate();
    }

    private void setFilterActive(TextView active, TextView... inactive) {
        active.setBackgroundResource(R.drawable.button_primary);
        active.setTextColor(getResources().getColor(R.color.white, null));
        for (TextView tv : inactive) {
            tv.setBackgroundResource(R.drawable.input_background);
            tv.setTextColor(getResources().getColor(R.color.text_secondary, null));
        }
    }

    private void showTxDetails(Transaction tx) {
        String cardName = "Карта";
        for (BankCard c : cards) {
            if (c.getId().equals(tx.getCardId())) {
                cardName = "TheFinder " + c.getType() + " " + c.getMaskedNumber();
                break;
            }
        }
        String type = tx.getType() == Transaction.Type.INCOME ? "Входящий" : "Исходящий";
        String amount = String.format(Locale.ROOT,
            tx.getType() == Transaction.Type.INCOME ? "+%.2f ₽" : "-%.2f ₽", tx.getAmount());

        android.widget.LinearLayout ll = new android.widget.LinearLayout(requireContext());
        ll.setOrientation(android.widget.LinearLayout.VERTICAL);
        ll.setPadding(48, 24, 48, 8);
        addDetailRow(ll, "Операция", tx.getCategory().icon + " " + tx.getTitle());
        addDetailRow(ll, "Тип", type);
        addDetailRow(ll, "Сумма", amount);
        addDetailRow(ll, "Карта", cardName);
        addDetailRow(ll, "Дата", tx.getDate());

        new android.app.AlertDialog.Builder(requireContext())
            .setTitle("Детали операции")
            .setView(ll)
            .setPositiveButton("Закрыть", null)
            .show();
    }

    private void addDetailRow(android.widget.LinearLayout parent, String label, String value) {
        android.widget.LinearLayout row = new android.widget.LinearLayout(requireContext());
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setPadding(0, 8, 0, 8);
        TextView tvLabel = new TextView(requireContext());
        tvLabel.setText(label + ": ");
        tvLabel.setTextColor(getResources().getColor(R.color.text_secondary, null));
        tvLabel.setTextSize(14);
        android.widget.LinearLayout.LayoutParams lp =
            new android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tvLabel.setLayoutParams(lp);
        TextView tvValue = new TextView(requireContext());
        tvValue.setText(value);
        tvValue.setTextColor(getResources().getColor(R.color.text_primary, null));
        tvValue.setTextSize(14);
        row.addView(tvLabel);
        row.addView(tvValue);
        parent.addView(row);
    }
}
