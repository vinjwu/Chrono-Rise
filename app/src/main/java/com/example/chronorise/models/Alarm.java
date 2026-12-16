package com.example.chronorise.models;

public class Alarm {
    public int id;
    public int userId;
    public String time;
    public String label;
    public String days;
    public boolean enabled;

    public Alarm(int id, int userId, String time, String label, String days, boolean enabled){
        this.id = id;
        this.userId = userId;
        this.time = time;
        this.label = label;
        this.days = days;
        this.enabled = enabled;
    }
}

