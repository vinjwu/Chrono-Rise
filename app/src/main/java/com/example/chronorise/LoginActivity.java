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

public class LoginActivity extends AppCompatActivity {

    EditText email, password;
    Button loginBtn;
    TextView createText;
    TextView forgotPassword;
    TextView tvSignUpLine;
    DatabaseHelper db;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);

        db = new DatabaseHelper(this);

        email = findViewById(R.id.loginEmail);
        password = findViewById(R.id.loginPassword);
        loginBtn = findViewById(R.id.loginButton);

        createText = findViewById(R.id.tvSignUpLine); // we'll set spannable on this
        forgotPassword = findViewById(R.id.forgotPassword);

        loginBtn.setOnClickListener(v -> {
            String e = email.getText().toString().trim();
            String p = password.getText().toString().trim();

            if (e.isEmpty() || p.isEmpty()) {
                Toast.makeText(this, "Please fill all fields", Toast.LENGTH_SHORT).show();
                return;
            }

            int userId = db.loginUser(e, p);

            if (userId != -1) {
                Intent i = new Intent(this, HomeActivity.class);
                i.putExtra("userId", userId);
                startActivity(i);
                finish();
            } else {
                Toast.makeText(this, "Incorrect credentials", Toast.LENGTH_SHORT).show();
            }
        });

        forgotPassword.setOnClickListener(v -> {
            Intent i = new Intent(this, ForgotPasswordActivity.class);
            startActivity(i);
        });

        setupSignUpSpannable();
    }

    private void setupSignUpSpannable() {
        String full = "Don't have an account? Sign up";
        SpannableString ss = new SpannableString(full);

        int start = full.indexOf("Sign up");
        int end = start + "Sign up".length();

        ClickableSpan signUpClick = new ClickableSpan() {
            @Override
            public void onClick(View widget) {
                startActivity(new Intent(LoginActivity.this, RegisterActivity.class));
            }
        };

        ss.setSpan(signUpClick, start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        ss.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        createText.setText(ss);
        createText.setMovementMethod(LinkMovementMethod.getInstance());

        createText.setHighlightColor(0x00000000); // transparent
    }
}

