package com.durov.thefinder.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import com.durov.thefinder.R;
import com.durov.thefinder.model.BankCard;
import com.durov.thefinder.model.Transaction;
import com.durov.thefinder.model.User;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class BankRepository {

    public interface Callback<T> { void onResult(T result, String error); }

    private static final String PREFS = "thefinder_session";
    private static final String KEY_USER_ID   = "user_id";
    private static final String KEY_USER_NAME = "user_name";
    private static final String KEY_USER_PHONE= "user_phone";

    private static BankRepository instance;
    private final SharedPreferences prefs;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    // Кеш данных
    private List<BankCard> cachedCards = null;
    private List<Transaction> cachedTransactions = null;

    private static final int[] CARD_BACKGROUNDS = {
        R.drawable.card_background,
        R.drawable.card_background_2,
        R.drawable.card_background_3
    };

    private BankRepository(Context ctx) {
        prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static BankRepository getInstance(Context ctx) {
        if (instance == null) instance = new BankRepository(ctx);
        return instance;
    }

    // ── Session ──────────────────────────────────────────────────────────────

    public boolean isLoggedIn() { return prefs.contains(KEY_USER_ID); }

    public User getCurrentUser() {
        String id = prefs.getString(KEY_USER_ID, null);
        if (id == null) return null;
        return new User(
            prefs.getString(KEY_USER_NAME, ""),
            prefs.getString(KEY_USER_PHONE, ""),
            ""   // pin not stored locally
        );
    }

    public String getCurrentUserId() { return prefs.getString(KEY_USER_ID, null); }

    public void logout() { prefs.edit().clear().apply(); cachedCards = null; cachedTransactions = null; }

    // ── Auth ─────────────────────────────────────────────────────────────────

    public void register(String name, String phone, String pin, Callback<User> cb) {
        executor.execute(() -> {
            try {
                String encodedPhone = phone.replace("+", "%2B");
                JSONArray existing = SupabaseClient.get("users", "phone=eq." + encodedPhone);
                if (existing.length() > 0) { post(cb, null, "Телефон уже зарегистрирован"); return; }

                String refCode = generateReferralCode();
                JSONObject body = new JSONObject();
                body.put("name", name);
                body.put("phone", phone);
                body.put("pin", pin);
                body.put("referral_code", refCode);
                JSONObject row = SupabaseClient.post("users", body);

                saveSession(row.getString("id"), name, phone);
                prefs.edit().putString("referral_code", refCode).apply();
                post(cb, new User(name, phone, pin), null);
            } catch (Exception e) { post(cb, null, e.getMessage()); }
        });
    }

    public void login(String phone, String pin, Callback<User> cb) {
        executor.execute(() -> {
            try {
                String encodedPhone = phone.replace("+", "%2B");
                JSONArray rows = SupabaseClient.get("users",
                    "phone=eq." + encodedPhone + "&pin=eq." + pin);
                if (rows.length() == 0) { post(cb, null, "Неверный телефон или PIN"); return; }

                JSONObject row = rows.getJSONObject(0);
                String name = row.getString("name");
                saveSession(row.getString("id"), name, phone);
                post(cb, new User(name, phone, pin), null);
            } catch (Exception e) { post(cb, null, e.getMessage()); }
        });
    }

    // ── Cards ─────────────────────────────────────────────────────────────────

    public void createCard(String type, Callback<BankCard> cb) {
        executor.execute(() -> {
            try {
                String userId = getCurrentUserId();
                if (userId == null) { post(cb, null, "Не авторизован"); return; }

                String number = generateCardNumber();
                String cvv    = generateCvv();
                String expiry = generateExpiry();
                String holder = prefs.getString(KEY_USER_NAME, "").toUpperCase(Locale.ROOT);

                JSONObject body = new JSONObject();
                body.put("user_id", userId);
                body.put("number", number);
                body.put("holder_name", holder);
                body.put("expiry", expiry);
                body.put("cvv", cvv);
                body.put("network", "Finder");
                body.put("type", type);
                body.put("balance", 1000.0);
                JSONObject row = SupabaseClient.post("cards", body);

                BankCard card = rowToCard(row);
                addTransactionRemote(card.getId(), "Приветственный бонус", 1000.0, "INCOME");
                cachedCards = null; cachedTransactions = null;
                post(cb, card, null);
            } catch (Exception e) { post(cb, null, e.getMessage()); }
        });
    }

    public void getCards(Callback<List<BankCard>> cb) {
        if (cachedCards != null) { post(cb, cachedCards, null); return; }
        executor.execute(() -> {
            try {
                String userId = getCurrentUserId();
                if (userId == null) { post(cb, new ArrayList<>(), null); return; }
                JSONArray rows = SupabaseClient.get("cards", "user_id=eq." + userId + "&order=created_at.asc");
                List<BankCard> list = new ArrayList<>();
                for (int i = 0; i < rows.length(); i++) list.add(rowToCard(rows.getJSONObject(i)));
                cachedCards = list;
                post(cb, list, null);
            } catch (Exception e) {
                android.util.Log.e("BankRepo", "getCards error: " + e.getMessage());
                post(cb, null, e.getMessage());
            }
        });
    }

    public void findCardByPhone(String phone, Callback<BankCard> cb) {
        executor.execute(() -> {
            try {
                String digits = phone.replaceAll("[^0-9]", "");
                String last10 = digits.length() >= 10 ? digits.substring(digits.length() - 10) : digits;

                // Все варианты формата
                String[] variants = {
                    "+7" + last10,
                    "8" + last10,
                    phone.trim(),
                };

                JSONArray users = new JSONArray();
                for (String variant : variants) {
                    // Энкодим + как %2B чтобы не потерялся в URL
                    String encoded = variant.replace("+", "%2B");
                    users = SupabaseClient.get("users", "phone=eq." + encoded);
                    android.util.Log.d("BankRepo", "findCardByPhone try: " + variant + " -> " + users.length());
                    if (users.length() > 0) break;
                }

                if (users.length() == 0) { post(cb, null, "Не найден"); return; }
                String userId = users.getJSONObject(0).getString("id");
                JSONArray cardRows = SupabaseClient.get("cards",
                    "user_id=eq." + userId + "&order=created_at.asc&limit=1");
                if (cardRows.length() == 0) { post(cb, null, "Нет карт"); return; }
                post(cb, rowToCard(cardRows.getJSONObject(0)), null);
            } catch (Exception e) {
                android.util.Log.e("BankRepo", "findCardByPhone error: " + e.getMessage());
                post(cb, null, e.getMessage());
            }
        });
    }

    public void getTotalBalance(Callback<Double> cb) {
        getCards((cards, err) -> {
            if (err != null) { cb.onResult(0.0, err); return; }
            double total = 0;
            for (BankCard c : cards) total += c.getBalance();
            cb.onResult(total, null);
        });
    }

    // ── Transfer / Top-up ────────────────────────────────────────────────────

    public void transfer(BankCard from, String toNumber, double amount, Callback<Boolean> cb) {
        executor.execute(() -> {
            try {
                if (amount <= 0) { post(cb, false, "Неверная сумма"); return; }
                if (from.isBlocked()) { post(cb, false, "Карта заблокирована"); return; }
                if (from.getBalance() < amount) { post(cb, false, "Недостаточно средств"); return; }

                // Проверка дневного лимита
                if (from.getDailyLimit() > 0) {
                    double todaySpent = getTodaySpent(from.getId());
                    if (todaySpent + amount > from.getDailyLimit()) {
                        post(cb, false, String.format(Locale.ROOT,
                            "Превышен дневной лимит (%.0f ₽). Потрачено сегодня: %.0f ₽",
                            from.getDailyLimit(), todaySpent));
                        return;
                    }
                }

                // Find recipient card
                JSONArray rows = SupabaseClient.get("cards", "number=eq." + toNumber);
                if (rows.length() == 0) { post(cb, false, "Карта не найдена"); return; }
                JSONObject toRow = rows.getJSONObject(0);
                String toId = toRow.getString("id");
                if (toId.equals(from.getId())) { post(cb, false, "Нельзя перевести на ту же карту"); return; }

                double toBalance = toRow.getDouble("balance");

                // Debit sender
                JSONObject debit = new JSONObject(); debit.put("balance", from.getBalance() - amount);
                SupabaseClient.patch("cards", "id=eq." + from.getId(), debit);

                // Credit recipient
                JSONObject credit = new JSONObject(); credit.put("balance", toBalance + amount);
                SupabaseClient.patch("cards", "id=eq." + toId, credit);

                String masked = "•••• " + toNumber.substring(12);
                addTransactionRemote(from.getId(), "Перевод → " + masked, amount, "OUTCOME");
                addTransactionRemote(toId, "Входящий перевод", amount, "INCOME");
                cachedCards = null; cachedTransactions = null;
                post(cb, true, null);
            } catch (Exception e) { post(cb, false, e.getMessage()); }
        });
    }

    public void topUp(BankCard card, double amount, Callback<Boolean> cb) {
        executor.execute(() -> {
            try {
                if (amount <= 0) { post(cb, false, "Неверная сумма"); return; }
                JSONObject body = new JSONObject();
                body.put("balance", card.getBalance() + amount);
                SupabaseClient.patch("cards", "id=eq." + card.getId(), body);
                addTransactionRemote(card.getId(), "Пополнение счёта", amount, "INCOME");
                cachedCards = null; cachedTransactions = null;
                post(cb, true, null);
            } catch (Exception e) { post(cb, false, e.getMessage()); }
        });
    }

    // ── Transactions ─────────────────────────────────────────────────────────

    public void getTransactions(Callback<List<Transaction>> cb) {
        if (cachedTransactions != null) { post(cb, cachedTransactions, null); return; }
        executor.execute(() -> {
            try {
                String userId = getCurrentUserId();
                // Используем cachedCards если есть, иначе отдельный запрос только за id
                List<String> cardIds = new ArrayList<>();
                if (cachedCards != null) {
                    for (BankCard c : cachedCards) cardIds.add(c.getId());
                } else {
                    JSONArray cardRows = SupabaseClient.get("cards", "user_id=eq." + userId + "&select=id");
                    for (int i = 0; i < cardRows.length(); i++)
                        cardIds.add(cardRows.getJSONObject(i).getString("id"));
                }
                if (cardIds.isEmpty()) { post(cb, new ArrayList<>(), null); return; }

                StringBuilder ids = new StringBuilder("(");
                for (int i = 0; i < cardIds.size(); i++) {
                    if (i > 0) ids.append(",");
                    ids.append(cardIds.get(i));
                }
                ids.append(")");

                JSONArray rows = SupabaseClient.get("transactions",
                    "card_id=in." + ids + "&order=created_at.desc");

                List<Transaction> list = new ArrayList<>();
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject o = rows.getJSONObject(i);
                    list.add(new Transaction(
                        o.getString("title"),
                        o.getDouble("amount"),
                        o.getString("created_at").substring(0, 16).replace("T", " "),
                        Transaction.Type.valueOf(o.getString("type")),
                        o.getString("card_id")
                    ));
                }
                cachedTransactions = list;
                post(cb, list, null);
            } catch (Exception e) { post(cb, null, e.getMessage()); }
        });
    }

    // ── Card management ───────────────────────────────────────────────────────

    public void blockCard(BankCard card, boolean block, Callback<Boolean> cb) {
        executor.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("blocked", block);
                SupabaseClient.patch("cards", "id=eq." + card.getId(), body);
                card.setBlocked(block);
                post(cb, true, null);
            } catch (Exception e) { post(cb, false, e.getMessage()); }
        });
    }

    public void setDailyLimit(BankCard card, double limit, Callback<Boolean> cb) {
        executor.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("daily_limit", limit);
                SupabaseClient.patch("cards", "id=eq." + card.getId(), body);
                card.setDailyLimit(limit);
                post(cb, true, null);
            } catch (Exception e) { post(cb, false, e.getMessage()); }
        });
    }

    public void changePin(String oldPin, String newPin, Callback<Boolean> cb) {
        executor.execute(() -> {
            try {
                String userId = getCurrentUserId();
                String phone = prefs.getString(KEY_USER_PHONE, "");
                String encodedPhone = phone.replace("+", "%2B");
                JSONArray rows = SupabaseClient.get("users",
                    "id=eq." + userId + "&pin=eq." + oldPin);
                if (rows.length() == 0) { post(cb, false, "Неверный текущий PIN"); return; }
                JSONObject body = new JSONObject();
                body.put("pin", newPin);
                SupabaseClient.patch("users", "id=eq." + userId, body);
                post(cb, true, null);
            } catch (Exception e) { post(cb, false, e.getMessage()); }
        });
    }

    // ── Referral ──────────────────────────────────────────────────────────────

    public String getMyReferralCode() {
        return prefs.getString("referral_code", null);
    }

    /** Загружает реферальный код текущего пользователя из Supabase и кеширует */
    public void loadReferralCode(Callback<String> cb) {
        String cached = prefs.getString("referral_code", null);
        if (cached != null) { post(cb, cached, null); return; }
        executor.execute(() -> {
            try {
                String userId = getCurrentUserId();
                if (userId == null) { post(cb, null, "Не авторизован"); return; }
                JSONArray rows = SupabaseClient.get("users", "id=eq." + userId + "&select=referral_code");
                if (rows.length() > 0) {
                    String code = rows.getJSONObject(0).optString("referral_code", null);
                    if (code != null && !code.isEmpty()) {
                        prefs.edit().putString("referral_code", code).apply();
                        post(cb, code, null);
                        return;
                    }
                }
                // Генерируем новый код
                String newCode = generateReferralCode();
                JSONObject body = new JSONObject();
                body.put("referral_code", newCode);
                SupabaseClient.patch("users", "id=eq." + userId, body);
                prefs.edit().putString("referral_code", newCode).apply();
                post(cb, newCode, null);
            } catch (Exception e) { post(cb, null, e.getMessage()); }
        });
    }

    /** Применяет реферальный код при регистрации — начисляет бонус обоим */
    public void applyReferralCode(String code, Callback<Boolean> cb) {
        executor.execute(() -> {
            try {
                String myId = getCurrentUserId();
                if (myId == null) { post(cb, false, "Не авторизован"); return; }

                // Ищем владельца кода
                JSONArray rows = SupabaseClient.get("users", "referral_code=eq." + code.toUpperCase());
                if (rows.length() == 0) { post(cb, false, "Код не найден"); return; }
                JSONObject referrer = rows.getJSONObject(0);
                String referrerId = referrer.getString("id");
                if (referrerId.equals(myId)) { post(cb, false, "Нельзя использовать свой код"); return; }

                // Проверяем, не использовал ли уже
                JSONArray already = SupabaseClient.get("referrals",
                    "invitee_id=eq." + myId + "&inviter_id=eq." + referrerId);
                if (already.length() > 0) { post(cb, false, "Код уже использован"); return; }

                // Записываем реферал
                JSONObject ref = new JSONObject();
                ref.put("inviter_id", referrerId);
                ref.put("invitee_id", myId);
                SupabaseClient.post("referrals", ref);

                // Бонус 500 ₽ обоим на первую карту
                giveReferralBonus(myId, "Реферальный бонус — добро пожаловать!");
                giveReferralBonus(referrerId, "Реферальный бонус — друг зарегистрировался!");

                post(cb, true, null);
            } catch (Exception e) { post(cb, false, e.getMessage()); }
        });
    }

    private void giveReferralBonus(String userId, String title) {
        try {
            JSONArray cardRows = SupabaseClient.get("cards",
                "user_id=eq." + userId + "&order=created_at.asc&limit=1");
            if (cardRows.length() == 0) return;
            JSONObject card = cardRows.getJSONObject(0);
            String cardId = card.getString("id");
            double balance = card.getDouble("balance");
            JSONObject upd = new JSONObject();
            upd.put("balance", balance + 500.0);
            SupabaseClient.patch("cards", "id=eq." + cardId, upd);
            addTransactionRemote(cardId, title, 500.0, "INCOME");
            cachedCards = null; cachedTransactions = null;
        } catch (Exception ignored) {}
    }

    private String generateReferralCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        StringBuilder sb = new StringBuilder();
        Random rnd = new Random();
        for (int i = 0; i < 8; i++) sb.append(chars.charAt(rnd.nextInt(chars.length())));
        return sb.toString();
    }

    // ── Favorites ─────────────────────────────────────────────────────────────

    public static class Favorite {
        public final String id;
        public final String name;
        public final String cardNumber;
        public Favorite(String id, String name, String cardNumber) {
            this.id = id; this.name = name; this.cardNumber = cardNumber;
        }
        @Override public String toString() { return name + " • " + cardNumber.substring(12); }
    }

    public void getFavorites(Callback<List<Favorite>> cb) {
        executor.execute(() -> {
            try {
                String userId = getCurrentUserId();
                if (userId == null) { post(cb, new ArrayList<>(), null); return; }
                JSONArray rows = SupabaseClient.get("favorites", "user_id=eq." + userId + "&order=created_at.asc");
                List<Favorite> list = new ArrayList<>();
                for (int i = 0; i < rows.length(); i++) {
                    JSONObject o = rows.getJSONObject(i);
                    list.add(new Favorite(o.getString("id"), o.getString("name"), o.getString("card_number")));
                }
                post(cb, list, null);
            } catch (Exception e) { post(cb, null, e.getMessage()); }
        });
    }

    public void addFavorite(String name, String cardNumber, Callback<Favorite> cb) {
        executor.execute(() -> {
            try {
                String userId = getCurrentUserId();
                JSONObject body = new JSONObject();
                body.put("user_id", userId);
                body.put("name", name);
                body.put("card_number", cardNumber);
                JSONObject row = SupabaseClient.post("favorites", body);
                post(cb, new Favorite(row.getString("id"), row.getString("name"), row.getString("card_number")), null);
            } catch (Exception e) { post(cb, null, e.getMessage()); }
        });
    }

    public void removeFavorite(String favoriteId, Callback<Boolean> cb) {
        executor.execute(() -> {
            try {
                SupabaseClient.delete("favorites", "id=eq." + favoriteId);
                post(cb, true, null);
            } catch (Exception e) { post(cb, false, e.getMessage()); }
        });
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private double getTodaySpent(String cardId) {
        try {
            String today = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT)
                .format(new java.util.Date());
            JSONArray rows = SupabaseClient.get("transactions",
                "card_id=eq." + cardId + "&type=eq.OUTCOME&created_at=gte." + today + "T00:00:00");
            double total = 0;
            for (int i = 0; i < rows.length(); i++)
                total += rows.getJSONObject(i).getDouble("amount");
            return total;
        } catch (Exception e) { return 0; }
    }

    private void addTransactionRemote(String cardId, String title, double amount, String type) {
        try {
            JSONObject body = new JSONObject();
            body.put("card_id", cardId);
            body.put("title", title);
            body.put("amount", amount);
            body.put("type", type);
            SupabaseClient.post("transactions", body);
        } catch (Exception ignored) {}
    }

    private BankCard rowToCard(JSONObject o) throws Exception {
        String type = o.getString("type");
        int bg = type.equals("Физическая") ? R.drawable.card_background_2 : R.drawable.card_background;
        boolean blocked = o.optBoolean("blocked", false);
        double dailyLimit = o.optDouble("daily_limit", 0.0);
        return new BankCard(
            o.getString("id"),
            o.getString("number"),
            o.getString("holder_name"),
            o.getString("expiry"),
            o.getString("cvv"),
            "Finder",
            type,
            o.getDouble("balance"),
            bg,
            blocked,
            dailyLimit
        );
    }

    private void saveSession(String id, String name, String phone) {
        prefs.edit()
            .putString(KEY_USER_ID, id)
            .putString(KEY_USER_NAME, name)
            .putString(KEY_USER_PHONE, phone)
            .apply();
    }

    private <T> void post(Callback<T> cb, T result, String error) {
        mainHandler.post(() -> cb.onResult(result, error));
    }

    private String generateCardNumber() {
        Random rnd = new Random();
        StringBuilder sb = new StringBuilder("8"); // Finder prefix
        for (int i = 1; i < 16; i++) sb.append(rnd.nextInt(10));
        return sb.toString();
    }

    private String generateCvv() {
        return String.format(Locale.ROOT, "%03d", new Random().nextInt(1000));
    }

    private String generateExpiry() {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.add(java.util.Calendar.YEAR, 4);
        return String.format(Locale.ROOT, "%02d/%02d",
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.YEAR) % 100);
    }
}
