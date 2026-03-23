package com.durov.thefinder.ui;

import android.app.AlertDialog;
import android.app.Dialog;
import android.os.Bundle;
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

import com.durov.thefinder.R;
import com.durov.thefinder.data.BankRepository;
import com.durov.thefinder.model.BankCard;

import java.util.Locale;

public class CardsFragment extends Fragment {

    private BankRepository repo;
    private LinearLayout cardsListContainer;

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_cards, container, false);
        repo = BankRepository.getInstance(requireContext());
        cardsListContainer = view.findViewById(R.id.cardsListContainer);
        view.findViewById(R.id.btnAddCard).setOnClickListener(v -> showCreateCardDialog());
        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshCards();
    }

    private void refreshCards() {
        repo.getCards((cards, err) -> {
            if (err != null) { Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show(); return; }
            cardsListContainer.removeAllViews();
            if (cards == null || cards.isEmpty()) {
                TextView empty = new TextView(requireContext());
                empty.setText(R.string.no_cards);
                empty.setTextColor(getResources().getColor(R.color.text_secondary, null));
                empty.setPadding(0, 32, 0, 0);
                empty.setTextSize(16);
                cardsListContainer.addView(empty);
                return;
            }
            for (BankCard card : cards) addCardView(card);
        });
    }

    private void addCardView(BankCard card) {
        View cv = LayoutInflater.from(requireContext())
            .inflate(R.layout.item_bank_card, cardsListContainer, false);

        ((TextView) cv.findViewById(R.id.tvCardNetwork)).setText(card.getNetwork());
        ((TextView) cv.findViewById(R.id.tvCardType)).setText("TheFinder " + card.getType());
        ((TextView) cv.findViewById(R.id.tvCardHolder)).setText(card.getHolderName());
        ((TextView) cv.findViewById(R.id.tvCardExpiry)).setText(card.getExpiry());

        TextView tvNum = cv.findViewById(R.id.tvCardNumber);
        tvNum.setText(card.getMaskedNumber());
        tvNum.setOnClickListener(v -> {
            if (tvNum.getText().toString().startsWith("•")) {
                String n = card.getNumber();
                tvNum.setText(n.substring(0,4)+" "+n.substring(4,8)+" "+n.substring(8,12)+" "+n.substring(12));
            } else tvNum.setText(card.getMaskedNumber());
        });
        tvNum.setOnLongClickListener(v -> {
            android.content.ClipboardManager cm = (android.content.ClipboardManager)
                requireContext().getSystemService(android.content.Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(android.content.ClipData.newPlainText("card", card.getNumber()));
            Toast.makeText(requireContext(), "Номер скопирован", Toast.LENGTH_SHORT).show();
            return true;
        });

        TextView tvCvv = cv.findViewById(R.id.tvCardCvv);
        tvCvv.setText("•••");
        tvCvv.setOnClickListener(v ->
            tvCvv.setText(tvCvv.getText().toString().equals("•••") ? card.getCvv() : "•••"));

        // Затемнение если заблокирована
        cv.setAlpha(card.isBlocked() ? 0.5f : 1.0f);

        cardsListContainer.addView(cv);

        // Баланс + кнопки управления
        LinearLayout controls = new LinearLayout(requireContext());
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setPadding(8, 4, 8, 16);

        TextView tvBalance = new TextView(requireContext());
        tvBalance.setText(String.format(Locale.ROOT, "Баланс: %.2f ₽", card.getBalance()));
        tvBalance.setTextColor(getResources().getColor(R.color.text_secondary, null));
        tvBalance.setTextSize(14);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tvBalance.setLayoutParams(lp);
        controls.addView(tvBalance);

        // Кнопка блокировки
        Button btnBlock = new Button(requireContext());
        btnBlock.setText(card.isBlocked() ? "🔓" : "🔒");
        btnBlock.setTextSize(16);
        btnBlock.setBackgroundResource(android.R.color.transparent);
        btnBlock.setPadding(8, 0, 8, 0);
        btnBlock.setOnClickListener(v -> {
            boolean newState = !card.isBlocked();
            repo.blockCard(card, newState, (ok, err) -> {
                if (ok) {
                    btnBlock.setText(newState ? "🔓" : "🔒");
                    cv.setAlpha(newState ? 0.5f : 1.0f);
                    Toast.makeText(requireContext(),
                        newState ? "Карта заблокирована" : "Карта разблокирована",
                        Toast.LENGTH_SHORT).show();
                }
            });
        });
        controls.addView(btnBlock);

        // Кнопка лимита
        Button btnLimit = new Button(requireContext());
        btnLimit.setText("⚙");
        btnLimit.setTextSize(16);
        btnLimit.setBackgroundResource(android.R.color.transparent);
        btnLimit.setPadding(8, 0, 8, 0);
        btnLimit.setOnClickListener(v -> showCardMenu(card));
        controls.addView(btnLimit);

        cardsListContainer.addView(controls);
    }

    private void showCardMenu(BankCard card) {
        String[] options = {"Показать QR-код", "Установить дневной лимит", "Убрать лимит"};
        new AlertDialog.Builder(requireContext())
            .setTitle("TheFinder " + card.getType())
            .setItems(options, (d, which) -> {
                if (which == 0) showQrDialog(card);
                else if (which == 1) showSetLimitDialog(card);
                else {
                    repo.setDailyLimit(card, 0, (ok, err) ->
                        Toast.makeText(requireContext(), "Лимит снят", Toast.LENGTH_SHORT).show());
                }
            }).show();
    }

    private void showQrDialog(BankCard card) {
        try {
            com.google.zxing.MultiFormatWriter writer = new com.google.zxing.MultiFormatWriter();
            com.google.zxing.common.BitMatrix matrix = writer.encode(
                card.getNumber(), com.google.zxing.BarcodeFormat.QR_CODE, 600, 600);
            int w = matrix.getWidth(), h = matrix.getHeight();
            int[] pixels = new int[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++)
                    pixels[y * w + x] = matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF;
            android.graphics.Bitmap bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
            bmp.setPixels(pixels, 0, w, 0, 0, w, h);

            android.widget.ImageView iv = new android.widget.ImageView(requireContext());
            iv.setImageBitmap(bmp);
            iv.setPadding(48, 48, 48, 16);

            android.widget.LinearLayout ll = new android.widget.LinearLayout(requireContext());
            ll.setOrientation(android.widget.LinearLayout.VERTICAL);
            ll.setGravity(android.view.Gravity.CENTER);
            android.widget.TextView tv = new android.widget.TextView(requireContext());
            tv.setText(card.getMaskedNumber());
            tv.setGravity(android.view.Gravity.CENTER);
            tv.setPadding(0, 0, 0, 32);
            ll.addView(iv);
            ll.addView(tv);

            new AlertDialog.Builder(requireContext())
                .setTitle("Мой QR для перевода")
                .setView(ll)
                .setPositiveButton("Закрыть", null)
                .show();
        } catch (Exception e) {
            Toast.makeText(requireContext(), "Ошибка генерации QR", Toast.LENGTH_SHORT).show();
        }
    }

    private void showSetLimitDialog(BankCard card) {
        EditText et = new EditText(requireContext());
        et.setHint("Сумма в ₽");
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (card.getDailyLimit() > 0)
            et.setText(String.format(Locale.ROOT, "%.0f", card.getDailyLimit()));

        new AlertDialog.Builder(requireContext())
            .setTitle("Дневной лимит переводов")
            .setView(et)
            .setPositiveButton("Сохранить", (d, w) -> {
                String s = et.getText().toString().trim();
                if (s.isEmpty()) return;
                double limit = Double.parseDouble(s);
                repo.setDailyLimit(card, limit, (ok, err) ->
                    Toast.makeText(requireContext(),
                        String.format(Locale.ROOT, "Лимит: %.0f ₽/день", limit),
                        Toast.LENGTH_SHORT).show());
            })
            .setNegativeButton("Отмена", null)
            .show();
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
                Toast.makeText(requireContext(), "Карта Finder создана!\n" + card.getMaskedNumber(), Toast.LENGTH_LONG).show();
                refreshCards();
                dialog.dismiss();
            });
        });
        dialog.show();
    }
}
