package com.durov.thefinder.model;

public class Transaction {
    public enum Type { INCOME, OUTCOME, TRANSFER }

    public enum Category {
        TRANSFER("↗", 0xFF5B8DEF),
        FOOD("🍔", 0xFFFF7043),
        TRANSPORT("🚗", 0xFF26C6DA),
        SHOPPING("🛍", 0xFFAB47BC),
        TOPUP("💰", 0xFF66BB6A),
        OTHER("📋", 0xFF90A4AE);

        public final String icon;
        public final int color;
        Category(String icon, int color) { this.icon = icon; this.color = color; }
    }

    private String title;
    private double amount;
    private String date;
    private Type type;
    private String cardId;
    private Category category;

    public Transaction(String title, double amount, String date, Type type, String cardId) {
        this.title = title;
        this.amount = amount;
        this.date = date;
        this.type = type;
        this.cardId = cardId;
        this.category = detectCategory(title, type);
    }

    private static Category detectCategory(String title, Type type) {
        if (type == Type.INCOME) return Category.TOPUP;
        String t = title.toLowerCase();
        if (t.contains("перевод")) return Category.TRANSFER;
        if (t.contains("еда") || t.contains("кафе") || t.contains("ресторан") || t.contains("food")) return Category.FOOD;
        if (t.contains("такси") || t.contains("метро") || t.contains("транспорт") || t.contains("автобус")) return Category.TRANSPORT;
        if (t.contains("магазин") || t.contains("покупка") || t.contains("shop")) return Category.SHOPPING;
        return Category.OTHER;
    }

    public String getTitle()      { return title; }
    public double getAmount()     { return amount; }
    public String getDate()       { return date; }
    public Type getType()         { return type; }
    public String getCardId()     { return cardId; }
    public Category getCategory() { return category; }
}
