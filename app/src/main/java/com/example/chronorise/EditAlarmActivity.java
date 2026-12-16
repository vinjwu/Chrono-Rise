package com.example.chronorise;

import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.example.chronorise.models.Alarm;

public class EditAlarmActivity extends AppCompatActivity {
    EditText etTime, etLabel; Button btnSave; DatabaseHelper db; int alarmId;

    @Override
    protected void onCreate(Bundle savedInstanceState){
        super.onCreate(savedInstanceState); setContentView(R.layout.activity_edit_alarm);
        db = new DatabaseHelper(this);
        etTime = findViewById(R.id.etTime); etLabel = findViewById(R.id.etLabel); btnSave = findViewById(R.id.btnSave);
        alarmId = getIntent().getIntExtra("alarmId", -1);
        if (alarmId!=-1){
            // load alarm
            Alarm a = db.getAlarmById(alarmId);
            if (a!=null){ etTime.setText(a.time); etLabel.setText(a.label); }
        }
        btnSave.setOnClickListener(v -> save());
    }

    private void save(){
        String time = etTime.getText().toString().trim(); String label = etLabel.getText().toString().trim();
        if (time.isEmpty()){ Toast.makeText(this, "time required", Toast.LENGTH_SHORT).show(); return; }
        db.updateAlarmFields(alarmId, time, label);
        Toast.makeText(this, "alarm updated", Toast.LENGTH_SHORT).show();
        finish();
    }
}
