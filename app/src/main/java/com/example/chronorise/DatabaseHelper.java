package com.example.chronorise;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.example.chronorise.models.Alarm;

import java.util.ArrayList;
import java.util.List;

public class DatabaseHelper extends SQLiteOpenHelper {
    public static final String DB_NAME = "chronorise.db";
    public static final int DB_VERSION = 2;

    // Tables & columns
    public static final String TABLE_USERS = "users";
    public static final String USER_ID = "id";
    public static final String USER_EMAIL = "email";
    public static final String USER_PASSWORD = "password";

    public static final String TABLE_ALARMS = "alarms";
    public static final String ALARM_ID = "id";
    public static final String ALARM_USER_ID = "user_id";
    public static final String ALARM_TIME = "time";
    public static final String ALARM_LABEL = "label";
    public static final String ALARM_DAYS = "days";
    public static final String ALARM_ENABLED = "enabled";
    public static final String ALARM_CHALLENGE = "challenge";
    public static final String ALARM_STEPS = "steps";


    public DatabaseHelper(Context ctx){
        super(ctx, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_USERS + " (" +
                USER_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                USER_EMAIL + " TEXT UNIQUE, " +
                USER_PASSWORD + " TEXT)");

        db.execSQL("CREATE TABLE " + TABLE_ALARMS + " (" +
                ALARM_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                ALARM_USER_ID + " INTEGER, " +
                ALARM_TIME + " TEXT, " +
                ALARM_LABEL + " TEXT, " +
                ALARM_DAYS + " TEXT, " +
                ALARM_CHALLENGE + " TEXT, " +  // NEW
                ALARM_STEPS + " INTEGER, " +    // NEW
                ALARM_ENABLED + " INTEGER)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldV, int newV) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_USERS);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_ALARMS);
        onCreate(db);
    }

    // USER FUNCTIONS
    public boolean registerUser(String email, String password) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(USER_EMAIL, email);
        cv.put(USER_PASSWORD, password);
        long result = db.insert(TABLE_USERS, null, cv);
        db.close();
        return result != -1;
    }

    // returns user id or -1
    public int loginUser(String email, String password) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery("SELECT " + USER_ID + " FROM " + TABLE_USERS + " WHERE " + USER_EMAIL + "=? AND " + USER_PASSWORD + "=?",
                new String[]{email, password});
        int id = -1;
        if (cursor.moveToFirst()) id = cursor.getInt(0);
        cursor.close();
        db.close();
        return id;
    }

    public boolean updatePassword(String email, String newPass) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("password", newPass);

        int rows = db.update("users", cv, "email=?", new String[]{email});
        return rows > 0;
    }


    // ALARM CRUD
    public long addAlarm(int userId, String time, String label, String challenge, int steps, boolean enabled) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(ALARM_USER_ID, userId);
        cv.put(ALARM_TIME, time);
        cv.put(ALARM_LABEL, label);
        cv.put(ALARM_CHALLENGE, challenge);
        cv.put(ALARM_STEPS, steps);
        cv.put(ALARM_ENABLED, enabled);
        long id = db.insert(TABLE_ALARMS, null, cv);
        db.close();
        return id;
    }


    // returns a list of Alarm models
    public List<Alarm> getAlarms(int userId) {
        List<Alarm> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.rawQuery("SELECT * FROM " + TABLE_ALARMS + " WHERE " + ALARM_USER_ID + "=?", new String[]{String.valueOf(userId)});
        if (c != null) {
            while (c.moveToNext()) {
                int id = c.getInt(c.getColumnIndexOrThrow(ALARM_ID));
                int uid = c.getInt(c.getColumnIndexOrThrow(ALARM_USER_ID));
                String time = c.getString(c.getColumnIndexOrThrow(ALARM_TIME));
                String label = c.getString(c.getColumnIndexOrThrow(ALARM_LABEL));
                String days = "";
                int idx = c.getColumnIndex(ALARM_DAYS);
                if (idx != -1) days = c.getString(idx);
                int enabledInt = c.getInt(c.getColumnIndexOrThrow(ALARM_ENABLED));
                boolean enabled = enabledInt == 1;
                list.add(new Alarm(id, uid, time, label, days, enabledInt == 1));
            }
            c.close();
        }
        db.close();
        return list;
    }

    // update alarm enabled flag
    public int updateAlarm(int alarmId, boolean enabled){
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(ALARM_ENABLED, enabled ? 1 : 0);
        int rows = db.update(TABLE_ALARMS, cv, ALARM_ID + "=?", new String[]{String.valueOf(alarmId)});
        db.close();
        return rows;
    }


    // get alarm by id
    public Alarm getAlarmById(int id){
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor c = db.rawQuery("SELECT * FROM " + TABLE_ALARMS + " WHERE " + ALARM_ID + "=?", new String[]{String.valueOf(id)});
        Alarm a = null;
        if (c != null && c.moveToFirst()){
            int aid = c.getInt(c.getColumnIndexOrThrow(ALARM_ID));
            int uid = c.getInt(c.getColumnIndexOrThrow(ALARM_USER_ID));
            String time = c.getString(c.getColumnIndexOrThrow(ALARM_TIME));
            String label = c.getString(c.getColumnIndexOrThrow(ALARM_LABEL));
            String days = "";
            int idx = c.getColumnIndex(ALARM_DAYS);
            if (idx != -1) days = c.getString(idx);
            int enabledInt = c.getInt(c.getColumnIndexOrThrow(ALARM_ENABLED));
            boolean enabled = enabledInt == 1;
            a = new Alarm(aid, uid, time, label, days, enabledInt==1);
        }
        if (c!=null) c.close();
        db.close();
        return a;
    }

    // update alarm fields (time, label)
    public int updateAlarmFields(int alarmId, String time, String label){
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(ALARM_TIME, time);
        cv.put(ALARM_LABEL, label);
        int rows = db.update(TABLE_ALARMS, cv, ALARM_ID + "=?", new String[]{String.valueOf(alarmId)});
        db.close();
        return rows;
    }

    // delete alarm
    public int deleteAlarm(int alarmId){
        SQLiteDatabase db = this.getWritableDatabase();
        int rows = db.delete(TABLE_ALARMS, ALARM_ID + "=?", new String[]{String.valueOf(alarmId)});
        db.close();
        return rows;
    }
}

