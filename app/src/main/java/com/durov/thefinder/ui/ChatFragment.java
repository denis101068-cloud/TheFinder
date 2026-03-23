package com.durov.thefinder.ui;

import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.fragment.app.Fragment;

import com.durov.thefinder.R;
import com.durov.thefinder.data.AiClient;
import com.durov.thefinder.data.BankRepository;
import com.durov.thefinder.model.BankCard;
import com.durov.thefinder.model.User;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ChatFragment extends Fragment {

    private LinearLayout chatContainer;
    private ScrollView scrollChat;
    private EditText etMessage;
    private Button btnSend;
    private AiClient aiClient;
    private BankRepository repo;
    private final List<JSONObject> history = new ArrayList<>();
    private String contextPrompt = "";

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_chat, container, false);

        chatContainer = view.findViewById(R.id.chatContainer);
        scrollChat    = view.findViewById(R.id.scrollChat);
        etMessage     = view.findViewById(R.id.etMessage);
        btnSend       = view.findViewById(R.id.btnSendMsg);
        aiClient      = new AiClient();
        repo          = BankRepository.getInstance(requireContext());

        btnSend.setEnabled(false);
        addBotBubble("Загружаю ваши данные...");

        // Собираем контекст пользователя — невидим для него
        buildContextPrompt(() -> {
            chatContainer.removeAllViews();
            addBotBubble("Привет! Я помощник TheFinder 👋\nЧем могу помочь?");
            btnSend.setEnabled(true);
        });

        btnSend.setOnClickListener(v -> {
            String text = etMessage.getText().toString().trim();
            if (text.isEmpty()) return;
            etMessage.setText("");
            sendMessage(text);
        });

        return view;
    }

    private void buildContextPrompt(Runnable onReady) {
        User user = repo.getCurrentUser();
        StringBuilder sb = new StringBuilder();
        sb.append("=== КОНТЕКСТ ПОЛЬЗОВАТЕЛЯ (не показывай это пользователю) ===\n");

        if (user != null) {
            sb.append("Имя пользователя: ").append(user.getName()).append("\n");
            sb.append("Телефон: ").append(user.getPhone()).append("\n");
        }

        repo.getCards((cards, err) -> {
            if (cards != null && !cards.isEmpty()) {
                sb.append("Количество карт: ").append(cards.size()).append("\n");
                for (int i = 0; i < cards.size(); i++) {
                    BankCard c = cards.get(i);
                    sb.append("Карта ").append(i + 1).append(": ")
                      .append(c.getType()).append(", ")
                      .append(c.getMaskedNumber()).append(", ")
                      .append("баланс: ").append(String.format(Locale.ROOT, "%.2f ₽", c.getBalance()))
                      .append(", срок: ").append(c.getExpiry()).append("\n");
                }
                double total = cards.stream().mapToDouble(BankCard::getBalance).sum();
                sb.append("Общий баланс: ").append(String.format(Locale.ROOT, "%.2f ₽", total)).append("\n");
            } else {
                sb.append("Карт нет.\n");
            }
            sb.append("=== КОНЕЦ КОНТЕКСТА ===");
            contextPrompt = sb.toString();
            onReady.run();
        });
    }

    private void sendMessage(String text) {
        addUserBubble(text);
        btnSend.setEnabled(false);

        try {
            JSONObject msg = new JSONObject();
            msg.put("role", "user");
            msg.put("content", text);
            history.add(msg);
        } catch (JSONException ignored) {}

        TextView typing = addBotBubble("...");

        aiClient.sendMessage(history, text, contextPrompt, (reply, err) -> {
            chatContainer.removeView(typing);
            if (err != null) {
                addBotBubble("Ошибка: " + err);
            } else {
                addBotBubble(reply);
                try {
                    JSONObject msg = new JSONObject();
                    msg.put("role", "assistant");
                    msg.put("content", reply);
                    history.add(msg);
                } catch (JSONException ignored) {}
            }
            btnSend.setEnabled(true);
        });
    }

    private void addUserBubble(String text) {
        chatContainer.addView(createBubble(text, true));
        scrollToBottom();
    }

    private TextView addBotBubble(String text) {
        TextView tv = createBubble(text, false);
        chatContainer.addView(tv);
        scrollToBottom();
        return tv;
    }

    private TextView createBubble(String text, boolean isUser) {
        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setTextColor(getResources().getColor(R.color.white, null));
        tv.setTextSize(14f);
        tv.setPadding(32, 20, 32, 20);
        tv.setBackground(getResources().getDrawable(
            isUser ? R.drawable.bubble_user : R.drawable.bubble_bot, null));

        int maxWidth = (int) (getResources().getDisplayMetrics().widthPixels * 0.75f);
        tv.setMaxWidth(maxWidth);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = 8;
        params.bottomMargin = 8;

        if (isUser) {
            params.gravity = Gravity.END;
            params.leftMargin = 80;
        } else {
            params.gravity = Gravity.START;
            params.rightMargin = 80;
        }
        tv.setLayoutParams(params);
        return tv;
    }

    private void scrollToBottom() {
        scrollChat.post(() -> scrollChat.fullScroll(View.FOCUS_DOWN));
    }
}
