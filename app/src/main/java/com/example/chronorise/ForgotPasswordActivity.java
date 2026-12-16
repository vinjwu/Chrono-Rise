package com.example.chronorise;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class ForgotPasswordActivity extends AppCompatActivity {

    EditText email, newPassword, confirmPassword;
    Button resetBtn;
    DatabaseHelper db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_forgot_password);

        db = new DatabaseHelper(this);

        email = findViewById(R.id.fpEmail);
        newPassword = findViewById(R.id.fpPassword);
        confirmPassword = findViewById(R.id.fpConfirmPassword);
        resetBtn = findViewById(R.id.fpResetButton);

        resetBtn.setOnClickListener(v -> {
            String e = email.getText().toString().trim();
            String p = newPassword.getText().toString().trim();
            String cp = confirmPassword.getText().toString().trim();

            if (e.isEmpty() || p.isEmpty() || cp.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show();
                return;
            }

            if (!p.equals(cp)) {
                Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show();
                return;
            }

            boolean ok = db.updatePassword(e, p);

            if (ok) {
                Toast.makeText(this, "Password updated!", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                Toast.makeText(this, "Email not found", Toast.LENGTH_SHORT).show();
            }
        });
    }
}

