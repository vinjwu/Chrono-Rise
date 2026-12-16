package com.example.chronorise;

import android.content.Intent;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

public class RegisterActivity extends AppCompatActivity {
    EditText email, password, confirmPassword;
    Button registerBtn;
    TextView createText;
    TextView tvLoginLine;
    DatabaseHelper db;
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);
        db = new DatabaseHelper(this);
        email = findViewById(R.id.registerEmail);
        password = findViewById(R.id.registerPassword);
        confirmPassword = findViewById(R.id.registerConfirmPassword);
        registerBtn = findViewById(R.id.registerButton);
        createText = findViewById(R.id.tvLoginLine);

        registerBtn.setOnClickListener(v -> {
            String e = email.getText().toString().trim();
            String p = password.getText().toString().trim();
            String cp = confirmPassword.getText().toString().trim();

            if (e.isEmpty() || p.isEmpty() || cp.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!p.equals(cp)) {
                Toast.makeText(this, "Passwords do not match", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) {
                Toast.makeText(this, "Invalid email format", Toast.LENGTH_SHORT).show();
                return;
            }
            boolean ok = db.registerUser(e, p);
            if (ok) {
                Toast.makeText(this, "Account created!", Toast.LENGTH_SHORT).show();
                finish();
            } else {
                Toast.makeText(this, "Email already exists", Toast.LENGTH_SHORT).show();
            }
        });

        setupLoginSpannable();
    }
    private void setupLoginSpannable() {
        String full = "Already have an account? Login";
        SpannableString ss = new SpannableString(full);

        // find start index of "Sign up"
        int start = full.indexOf("Login");
        int end = start + "Login".length();

        // Make Sign up clickable:
        ClickableSpan loginClick = new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                // open RegisterActivity
                startActivity(new Intent(RegisterActivity.this, LoginActivity.class));
            }
        };

        ss.setSpan(loginClick, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        createText.setText(ss);
        // Enable clickable spans
        createText.setMovementMethod(LinkMovementMethod.getInstance());
        // Optional: remove highlight on click (so it doesn't look like a link). Keep default if you like.
        createText.setHighlightColor(0x00000000); // transparent
    }
}

