package com.durov.thefinder;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.durov.thefinder.data.BankRepository;

public class RegisterActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        EditText etName     = findViewById(R.id.etName);
        EditText etPhone    = findViewById(R.id.etPhone);
        EditText etPin      = findViewById(R.id.etPin);
        EditText etReferral = findViewById(R.id.etReferralCode);
        Button btnReg       = findViewById(R.id.btnRegister);
        Button btnLogin     = findViewById(R.id.btnGoLogin);
        ProgressBar pb      = findViewById(R.id.progressBar);

        // Если пришли с реферальной ссылкой — подставляем код
        String refFromIntent = getIntent().getStringExtra("referral_code");
        if (refFromIntent != null) etReferral.setText(refFromIntent);

        BankRepository repo = BankRepository.getInstance(this);

        btnReg.setOnClickListener(v -> {
            String name     = etName.getText().toString().trim();
            String phone    = etPhone.getText().toString().trim();
            String pin      = etPin.getText().toString().trim();
            String refCode  = etReferral.getText().toString().trim().toUpperCase();

            if (name.isEmpty())       { Toast.makeText(this, "Введите имя", Toast.LENGTH_SHORT).show(); return; }
            if (phone.isEmpty())      { Toast.makeText(this, "Введите телефон", Toast.LENGTH_SHORT).show(); return; }
            if (!isValidPhone(phone)) { etPhone.setError("Введите номер в формате +7XXXXXXXXXX или 8XXXXXXXXXX"); return; }
            if (pin.length() != 4)    { Toast.makeText(this, "PIN — 4 цифры", Toast.LENGTH_SHORT).show(); return; }

            pb.setVisibility(View.VISIBLE);
            btnReg.setEnabled(false);

            repo.register(name, phone, pin, (user, err) -> {
                if (err != null) {
                    pb.setVisibility(View.GONE);
                    btnReg.setEnabled(true);
                    Toast.makeText(this, err, Toast.LENGTH_SHORT).show();
                    return;
                }
                // Применяем реферальный код если введён
                if (!refCode.isEmpty()) {
                    repo.applyReferralCode(refCode, (ok, refErr) -> {
                        pb.setVisibility(View.GONE);
                        btnReg.setEnabled(true);
                        if (ok) Toast.makeText(this, "🎁 Реферальный бонус 500 ₽ зачислен!", Toast.LENGTH_LONG).show();
                        else if (refErr != null) Toast.makeText(this, "Код не применён: " + refErr, Toast.LENGTH_SHORT).show();
                        goToMain();
                    });
                } else {
                    pb.setVisibility(View.GONE);
                    btnReg.setEnabled(true);
                    goToMain();
                }
            });
        });

        btnLogin.setOnClickListener(v -> finish());
    }

    private void goToMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    private boolean isValidPhone(String phone) {
        return phone.matches("(\\+7|8)[0-9]{10}");
    }
}
