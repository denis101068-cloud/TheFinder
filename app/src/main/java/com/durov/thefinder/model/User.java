package com.durov.thefinder.model;

public class User {
    private String name;
    private String phone;
    private String pin;

    public User(String name, String phone, String pin) {
        this.name = name;
        this.phone = phone;
        this.pin = pin;
    }

    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getPin() { return pin; }
}
