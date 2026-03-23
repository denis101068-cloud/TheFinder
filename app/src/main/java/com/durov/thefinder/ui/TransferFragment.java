package com.durov.thefinder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.fragment.app.Fragment;

import com.durov.thefinder.R;
import com.durov.thefinder.data.BankRepository;
import com.durov.thefinder.model.BankCard;
import com.journeyapps.barcodescanner.ScanContract;
import com.journeyapps.barcodescanner.ScanOptions;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TransferFragment extends Fragment {

    private static final int MODE_CARD  = 0;
    private static final int MODE_PHONE = 1;
    private int currentMode = MODE_CARD;

    private BankRepository repo;
    private List<BankCard> cards = new ArrayList<>();
    private ArrayAdapter<BankCard> spinnerAdapter;
    private Spinner spinnerFrom;
    private TextView tvStatus;

    // Phone mode
    private EditText etRecipientPhone;
    private LinearLayout layoutFoundUser;
    private TextView tvFoundUserName, tvFoundUserPhone;
    private String resolvedCardNumber = null;
    private String resolvedHolderName = null;

    // Favorites
    private List<BankRepository.Favorite> favorites = new ArrayList<>();
    private ArrayAdapter<BankRepository.Favorite> favAdapter;
    private ListView lvFavorites;
    private LinearLayout layoutFavorites;

    private ActivityResultLauncher<Intent> contactPicker;
    private ActivityResultLauncher<ScanOptions> qrScanner;
    private EditText etCardField;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        contactPicker = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Uri contactUri = result.getData().getData();
                    String phone = getPhoneFromContact(contactUri);
                    if (phone != null) {
                        etRecipientPhone.setText(phone);
                        lookupByPhone(phone);
                    }
                }
            });

        qrScanner = registerForActivityResult(new ScanContract(), result -> {
            if (result.getContents() != null) {
                String scanned = result.getContents().replaceAll("\\s", "");
                if (scanned.length() == 16 && scanned.matches("[0-9]+")) {
                    if (etCardField != null) etCardField.setText(scanned);
                } else {
                    Toast.makeText(requireContext(), "Неверный QR-код", Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_transfer, container, false);
        repo = BankRepository.getInstance(requireContext());

        spinnerFrom      = view.findViewById(R.id.spinnerFromCard);
        EditText etCard  = view.findViewById(R.id.etRecipientCard);
        etCardField      = etCard;
        EditText etAmount= view.findViewById(R.id.etAmount);
        Button btnSend   = view.findViewById(R.id.btnSend);
        tvStatus         = view.findViewById(R.id.tvTransferStatus);

        Button btnScanQr = view.findViewById(R.id.btnScanQr);
        btnScanQr.setOnClickListener(v -> {
            ScanOptions options = new ScanOptions();
            options.setPrompt("Наведите камеру на QR-код карты");
            options.setBeepEnabled(true);
            options.setOrientationLocked(true);
            qrScanner.launch(options);
        });

        LinearLayout blockByCard  = view.findViewById(R.id.blockByCard);
        LinearLayout blockByPhone = view.findViewById(R.id.blockByPhone);
        TextView tabByCard        = view.findViewById(R.id.tabByCard);
        TextView tabByPhone       = view.findViewById(R.id.tabByPhone);

        etRecipientPhone = view.findViewById(R.id.etRecipientPhone);
        layoutFoundUser  = view.findViewById(R.id.layoutFoundUser);
        tvFoundUserName  = view.findViewById(R.id.tvFoundUserName);
        tvFoundUserPhone = view.findViewById(R.id.tvFoundUserPhone);
        Button btnPickContact = view.findViewById(R.id.btnPickContact);

        // Favorites
        lvFavorites    = view.findViewById(R.id.lvFavorites);
        layoutFavorites = view.findViewById(R.id.layoutFavorites);
        Button btnAddFavorite = view.findViewById(R.id.btnAddFavorite);

        favAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_list_item_1, favorites);
        lvFavorites.setAdapter(favAdapter);

        lvFavorites.setOnItemClickListener((parent, v, pos, id) -> {
            BankRepository.Favorite fav = favorites.get(pos);
            etCard.setText(fav.cardNumber);
            setStatus("Получатель: " + fav.name, true);
        });

        lvFavorites.setOnItemLongClickListener((parent, v, pos, id) -> {
            BankRepository.Favorite fav = favorites.get(pos);
            new AlertDialog.Builder(requireContext())
                .setTitle("Удалить из избранного?")
                .setMessage(fav.name + " • •••• " + fav.cardNumber.substring(12))
                .setPositiveButton("Удалить", (d, w) -> {
                    repo.removeFavorite(fav.id, (ok, err) -> {
                        if (ok) { favorites.remove(pos); favAdapter.notifyDataSetChanged(); }
                        else Toast.makeText(requireContext(), "Ошибка: " + err, Toast.LENGTH_SHORT).show();
                    });
                })
                .setNegativeButton("Отмена", null)
                .show();
            return true;
        });

        btnAddFavorite.setOnClickListener(v -> {
            String cardNum = etCard.getText().toString().trim().replaceAll("\\s", "");
            if (cardNum.length() != 16) { setStatus("Введите номер карты для сохранения", false); return; }
            EditText etName = new EditText(requireContext());
            etName.setHint("Имя получателя");
            new AlertDialog.Builder(requireContext())
                .setTitle("Добавить в избранное")
                .setView(etName)
                .setPositiveButton("Сохранить", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    if (name.isEmpty()) name = "•••• " + cardNum.substring(12);
                    String finalName = name;
                    repo.addFavorite(finalName, cardNum, (fav, err) -> {
                        if (fav != null) {
                            favorites.add(fav);
                            favAdapter.notifyDataSetChanged();
                            Toast.makeText(requireContext(), "Сохранено в избранное", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(requireContext(), "Ошибка: " + err, Toast.LENGTH_SHORT).show();
                        }
                    });
                })
                .setNegativeButton("Отмена", null)
                .show();
        });

        // Spinner
        spinnerAdapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_item, cards);
        spinnerAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerFrom.setAdapter(spinnerAdapter);

        repo.getCards((result, err) -> {
            if (result != null) { cards.addAll(result); spinnerAdapter.notifyDataSetChanged(); }
            if (cards.isEmpty()) { setStatus("Сначала создайте карту", false); btnSend.setEnabled(false); }
        });

        // Tab switching
        tabByCard.setOnClickListener(v -> {
            currentMode = MODE_CARD;
            blockByCard.setVisibility(View.VISIBLE);
            blockByPhone.setVisibility(View.GONE);
            layoutFavorites.setVisibility(View.VISIBLE);
            tabByCard.setBackgroundResource(R.drawable.button_primary);
            tabByCard.setTextColor(getResources().getColor(R.color.white, null));
            tabByPhone.setBackgroundResource(android.R.color.transparent);
            tabByPhone.setTextColor(getResources().getColor(R.color.text_secondary, null));
            resolvedCardNumber = null;
        });

        tabByPhone.setOnClickListener(v -> {
            currentMode = MODE_PHONE;
            blockByCard.setVisibility(View.GONE);
            blockByPhone.setVisibility(View.VISIBLE);
            layoutFavorites.setVisibility(View.GONE);
            tabByPhone.setBackgroundResource(R.drawable.button_primary);
            tabByPhone.setTextColor(getResources().getColor(R.color.white, null));
            tabByCard.setBackgroundResource(android.R.color.transparent);
            tabByCard.setTextColor(getResources().getColor(R.color.text_secondary, null));
        });

        // Pick contact
        btnPickContact.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
            contactPicker.launch(intent);
        });

        // Auto-lookup when phone typed
        etRecipientPhone.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            public void onTextChanged(CharSequence s, int st, int b, int c) {}
            public void afterTextChanged(Editable s) {
                String phone = s.toString().trim().replaceAll("[^0-9+]", "");
                resolvedCardNumber = null;
                layoutFoundUser.setVisibility(View.GONE);
                if (phone.length() >= 10) lookupByPhone(phone);
            }
        });

        // Send
        btnSend.setOnClickListener(v -> {
            String amtStr = etAmount.getText().toString().trim();
            if (amtStr.isEmpty()) { setStatus("Введите сумму", false); return; }
            double amount;
            try { amount = Double.parseDouble(amtStr); }
            catch (NumberFormatException e) { setStatus("Неверная сумма", false); return; }

            BankCard from = (BankCard) spinnerFrom.getSelectedItem();
            if (from == null) return;

            String recipientNum;
            if (currentMode == MODE_CARD) {
                recipientNum = etCard.getText().toString().trim().replaceAll("\\s", "");
                if (recipientNum.length() != 16) { setStatus("Введите 16-значный номер карты", false); return; }
            } else {
                if (resolvedCardNumber == null) { setStatus("Пользователь не найден", false); return; }
                recipientNum = resolvedCardNumber;
            }

            btnSend.setEnabled(false);
            repo.transfer(from, recipientNum, amount, (ok, err) -> {
                btnSend.setEnabled(true);
                if (err != null) { setStatus(err, false); return; }
                setStatus(String.format(Locale.ROOT, "✓ Переведено %.2f ₽", amount), true);
                etCard.setText("");
                etAmount.setText("");
                etRecipientPhone.setText("");
                layoutFoundUser.setVisibility(View.GONE);
                resolvedCardNumber = null;
                cards.clear();
                repo.getCards((r, e) -> { if (r != null) { cards.addAll(r); spinnerAdapter.notifyDataSetChanged(); } });
            });
        });

        return view;
    }

    @Override
    public void onResume() {
        super.onResume();
        favorites.clear();
        repo.getFavorites((list, err) -> {
            if (list != null) { favorites.addAll(list); favAdapter.notifyDataSetChanged(); }
        });
    }

    private void lookupByPhone(String phone) {
        repo.findCardByPhone(phone, (card, err) -> {
            if (card != null) {
                resolvedCardNumber = card.getNumber();
                resolvedHolderName = card.getHolderName();
                tvFoundUserName.setText(card.getHolderName());
                tvFoundUserPhone.setText(phone);
                layoutFoundUser.setVisibility(View.VISIBLE);
                setStatus("", true);
            } else {
                resolvedCardNumber = null;
                layoutFoundUser.setVisibility(View.GONE);
                if (phone.length() >= 11) setStatus("Пользователь не найден в TheFinder", false);
            }
        });
    }

    private String getPhoneFromContact(Uri contactUri) {
        try (Cursor cursor = requireContext().getContentResolver().query(
                contactUri,
                new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getString(0);
            }
        } catch (Exception e) { /* ignore */ }
        return null;
    }

    private void setStatus(String msg, boolean success) {
        tvStatus.setText(msg);
        tvStatus.setTextColor(getResources().getColor(
            success ? R.color.green_positive : R.color.red_negative, null));
    }
}
