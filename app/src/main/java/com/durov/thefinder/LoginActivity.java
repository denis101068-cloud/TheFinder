package com.durov.thefinder;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.core.content.ContextCompat;

import com.durov.thefinder.data.BankRepository;

public class LoginActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        BankRepository repo = BankRepository.getInstance(this);
        if (repo.isLoggedIn()) {
            // Если уже залогинен — предложить биометрию
            if (isBiometricAvailable()) {
                showBiometricPrompt(() -> startMain());
                return;
            }
            startMain();
            return;
        }

        setContentView(R.layout.activity_login);

        EditText etPhone = findViewById(R.id.etPhone);
        EditText etPin   = findViewById(R.id.etPin);
        Button btnLogin  = findViewById(R.id.btnLogin);
        Button btnGoReg  = findViewById(R.id.btnGoRegister);
        ProgressBar pb   = findViewById(R.id.progressBar);

        btnLogin.setOnClickListener(v -> {
            String phone = etPhone.getText().toString().trim();
            String pin   = etPin.getText().toString().trim();
            if (phone.isEmpty() || pin.isEmpty()) {
                Toast.makeText(this, "Заполните все поля", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!isValidPhone(phone)) {
                etPhone.setError("Введите номер в формате +7XXXXXXXXXX или 8XXXXXXXXXX");
                return;
            }
            pb.setVisibility(View.VISIBLE);
            btnLogin.setEnabled(false);
            repo.login(phone, pin, (user, err) -> {
                pb.setVisibility(View.GONE);
                btnLogin.setEnabled(true);
                if (err != null) Toast.makeText(this, err, Toast.LENGTH_SHORT).show();
                else startMain();
            });
        });

        btnGoReg.setOnClickListener(v ->
            startActivity(new Intent(this, RegisterActivity.class)));
    }

    private void showBiometricPrompt(Runnable onSuccess) {
        setContentView(R.layout.activity_login_biometric);

        BiometricPrompt.PromptInfo promptInfo = new BiometricPrompt.PromptInfo.Builder()
            .setTitle("TheFinder")
            .setSubtitle("Войдите с помощью отпечатка пальца")
            .setNegativeButtonText("Использовать PIN")
            .build();

        BiometricPrompt biometricPrompt = new BiometricPrompt(this,
            ContextCompat.getMainExecutor(this),
            new BiometricPrompt.AuthenticationCallback() {
                @Override
                public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                    onSuccess.run();
                }

                @Override
                public void onAuthenticationError(int errorCode, CharSequence errString) {
                    // Пользователь нажал "Использовать PIN" — показываем обычный экран
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON ||
                        errorCode == BiometricPrompt.ERROR_USER_CANCELED) {
                        BankRepository.getInstance(LoginActivity.this).logout();
                        recreate();
                    }
                }

                @Override
                public void onAuthenticationFailed() {
                    Toast.makeText(LoginActivity.this, "Не распознан", Toast.LENGTH_SHORT).show();
                }
            });

        biometricPrompt.authenticate(promptInfo);
    }

    private boolean isBiometricAvailable() {
        BiometricManager bm = BiometricManager.from(this);
        return bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            == BiometricManager.BIOMETRIC_SUCCESS;
    }

    private boolean isValidPhone(String phone) {
        return phone.matches("(\\+7|8)[0-9]{10}");
    }

    private void startMain() {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}
