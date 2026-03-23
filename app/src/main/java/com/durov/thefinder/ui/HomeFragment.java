package com.durov.thefinder.ui;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import com.durov.thefinder.LoginActivity;
import com.durov.thefinder.R;
import com.durov.thefinder.data.BankRepository;
import com.durov.thefinder.model.BankCard;
import com.durov.thefinder.model.User;

import java.util.List;
import java.util.Locale;

public class HomeFragment extends Fragment {

    private BankRepository repo;
    private LinearLayout cardsContainer;
    private TextView tvTotalBalance, tvUserName;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);
        repo = BankRepository.getInstance(requireContext());

        tvUserName     = view.findViewById(R.id.tvUserName);
        tvTotalBalance = view.findViewById(R.id.tvTotalBalance);
        cardsContainer = view.findViewById(R.id.cardsContainer);

        User user = repo.getCurrentUser();
        if (user != null) tvUserName.setText(user.getName());

        view.findViewById(R.id.btnLogout).setOnClickListener(v -> {
            repo.logout();
            startActivity(new Intent(requireContext(), LoginActivity.class));
            requireActivity().finish();
        });

        view.findViewById(R.id.btnCreateCard).setOnClickListener(v -> showCreateCardDialog());
        view.findViewById(R.id.btnTopUp).setOnClickListener(v -> showTopUpDialog());
        view.findViewById(R.id.btnQuickTransfer).setOnClickListener(v ->
            requireActivity().getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragmentContainer, new TransferFragment()).commit());
        view.findViewById(R.id.btnChangePin).setOnClickListener(v -> showChangePinDialog());

        // Реферальный код
        TextView tvReferralCode = view.findViewById(R.id.tvReferralCode);
        repo.loadReferralCode((code, err) -> {
            if (code != null) tvReferralCode.setText(code);
            else tvReferralCode.setText("—");
        });

        view.findViewById(R.id.btnShareReferral).setOnClickListener(v -> {
            String code = tvReferralCode.getText().toString();
            if (code.equals("—") || code.equals("Загрузка...")) return;
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT,
                "Привет! Регистрируйся в TheFinder Bank по моему коду " + code +
                " — получишь 500 ₽ бонус на счёт!");
            startActivity(Intent.createChooser(share, "Поделиться кодом"));
        });

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshUI();
    }

    @Override
    public void onPause() {
        super.onPause();
        Log.d("TAG!!!!!!!!!!!", "onPause: ");
    }

    public void refreshUI() {
        if (tvTotalBalance == null || cardsContainer == null) return;
        repo.getTotalBalance((total, err) -> {
            if (total != null) tvTotalBalance.setText(String.format(Locale.ROOT, "%.2f ₽", total));
        });
        repo.getCards((cards, err) -> {
            if (err != null) { Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show(); return; }
            cardsContainer.removeAllViews();
            if (cards == null || cards.isEmpty()) {
                TextView empty = new TextView(requireContext());
                empty.setText(R.string.no_cards);
                empty.setTextColor(getResources().getColor(R.color.text_secondary, null));
                empty.setPadding(0, 16, 0, 16);
                cardsContainer.addView(empty);
            } else {
                for (BankCard card : cards) addCardView(card);
            }
        });
    }

    private void addCardView(BankCard card) {
        View cv = LayoutInflater.from(requireContext()).inflate(R.layout.item_bank_card, cardsContainer, false);
        ((TextView) cv.findViewById(R.id.tvCardNetwork)).setText(card.getNetwork());
        ((TextView) cv.findViewById(R.id.tvCardType)).setText("TheFinder " + card.getType());
        TextView tvNum = cv.findViewById(R.id.tvCardNumber);
        tvNum.setText(card.getMaskedNumber());
        tvNum.setOnClickListener(v -> {
            if (tvNum.getText().toString().startsWith("•")) {
                String n = card.getNumber();
                tvNum.setText(n.substring(0,4)+" "+n.substring(4,8)+" "+n.substring(8,12)+" "+n.substring(12));
            } else {
                tvNum.setText(card.getMaskedNumber());
            }
        });
        ((TextView) cv.findViewById(R.id.tvCardHolder)).setText(card.getHolderName());
        ((TextView) cv.findViewById(R.id.tvCardExpiry)).setText(card.getExpiry());

        TextView tvCvv = cv.findViewById(R.id.tvCardCvv);
        tvCvv.setText("•••");
        tvCvv.setOnClickListener(v ->
            tvCvv.setText(tvCvv.getText().toString().equals("•••") ? card.getCvv() : "•••"));

        TextView tvBalance = new TextView(requireContext());
        tvBalance.setText(String.format(Locale.ROOT, "Баланс: %.2f ₽", card.getBalance()));
        tvBalance.setTextColor(getResources().getColor(R.color.text_secondary, null));
        tvBalance.setTextSize(13);
        tvBalance.setPadding(0, 4, 0, 8);

        cardsContainer.addView(cv);
        cardsContainer.addView(tvBalance);
    }

    private void showCreateCardDialog() {
        Dialog dialog = new Dialog(requireContext());
        dialog.setContentView(R.layout.dialog_create_card);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }
        RadioGroup rgCardType = dialog.findViewById(R.id.rgCardType);
        Button btnConfirm     = dialog.findViewById(R.id.btnConfirmCreate);

        btnConfirm.setOnClickListener(v -> {
            String type = rgCardType.getCheckedRadioButtonId() == R.id.rbVirtual ? "Виртуальная" : "Физическая";
            btnConfirm.setEnabled(false);
            repo.createCard(type, (card, err) -> {
                btnConfirm.setEnabled(true);
                if (err != null) { Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show(); return; }
                Toast.makeText(requireContext(), "Карта Finder создана: " + card.getMaskedNumber(), Toast.LENGTH_LONG).show();
                refreshUI();
                dialog.dismiss();
            });
        });
        dialog.show();
    }

    private void showTopUpDialog() {
        repo.getCards((cards, err) -> {
            if (cards == null || cards.isEmpty()) {
                Toast.makeText(requireContext(), "Сначала создайте карту", Toast.LENGTH_SHORT).show();
                return;
            }
            Dialog dialog = new Dialog(requireContext());
            View dv = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_topup, null);
            dialog.setContentView(dv);
            if (dialog.getWindow() != null) {
                dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
            }
            android.widget.Spinner spinner = dv.findViewById(R.id.spinnerCard);
            EditText etAmount = dv.findViewById(R.id.etTopUpAmount);
            Button btnConfirm = dv.findViewById(R.id.btnConfirmTopUp);

            android.widget.ArrayAdapter<BankCard> adapter = new android.widget.ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_item, cards);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner.setAdapter(adapter);

            btnConfirm.setOnClickListener(v -> {
                String amtStr = etAmount.getText().toString().trim();
                if (amtStr.isEmpty()) return;
                double amount = Double.parseDouble(amtStr);
                BankCard selected = (BankCard) spinner.getSelectedItem();
                btnConfirm.setEnabled(false);
                repo.topUp(selected, amount, (ok, e) -> {
                    btnConfirm.setEnabled(true);
                    if (e != null) { Toast.makeText(requireContext(), e, Toast.LENGTH_SHORT).show(); return; }
                    Toast.makeText(requireContext(),
                        String.format(Locale.ROOT, "+%.2f ₽ зачислено", amount), Toast.LENGTH_SHORT).show();
                    refreshUI();
                    dialog.dismiss();
                });
            });
            dialog.show();
        });
    }

    private void showChangePinDialog() {
        android.widget.LinearLayout ll = new android.widget.LinearLayout(requireContext());
        ll.setOrientation(android.widget.LinearLayout.VERTICAL);
        ll.setPadding(48, 16, 48, 0);

        android.widget.EditText etOld = new android.widget.EditText(requireContext());
        etOld.setHint("Текущий PIN");
        etOld.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        android.widget.EditText etNew = new android.widget.EditText(requireContext());
        etNew.setHint("Новый PIN (4 цифры)");
        etNew.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        android.widget.EditText etConfirm = new android.widget.EditText(requireContext());
        etConfirm.setHint("Повторите новый PIN");
        etConfirm.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);

        ll.addView(etOld);
        ll.addView(etNew);
        ll.addView(etConfirm);

        new android.app.AlertDialog.Builder(requireContext())
            .setTitle("Смена PIN")
            .setView(ll)
            .setPositiveButton("Сохранить", (d, w) -> {
                String oldPin = etOld.getText().toString().trim();
                String newPin = etNew.getText().toString().trim();
                String confirm = etConfirm.getText().toString().trim();
                if (newPin.length() != 4) { Toast.makeText(requireContext(), "PIN — 4 цифры", Toast.LENGTH_SHORT).show(); return; }
                if (!newPin.equals(confirm)) { Toast.makeText(requireContext(), "PIN не совпадает", Toast.LENGTH_SHORT).show(); return; }
                repo.changePin(oldPin, newPin, (ok, err) ->
                    Toast.makeText(requireContext(), ok ? "PIN изменён" : err, Toast.LENGTH_SHORT).show());
            })
            .setNegativeButton("Отмена", null)
            .show();
    }
}
