package com.durov.thefinder.model;

public class BankCard {
    private String id;
    private String number;
    private String maskedNumber;
    private String holderName;
    private String expiry;
    private String cvv;
    private String network;
    private String type;
    private double balance;
    private int backgroundRes;
    private boolean blocked;
    private double dailyLimit;   // 0 = без лимита

    public BankCard(String id, String number, String holderName,
                    String expiry, String cvv, String network,
                    String type, double balance, int backgroundRes,
                    boolean blocked, double dailyLimit) {
        this.id = id;
        this.number = number;
        this.maskedNumber = "•••• •••• •••• " + number.substring(12);
        this.holderName = holderName;
        this.expiry = expiry;
        this.cvv = cvv;
        this.network = network;
        this.type = type;
        this.balance = balance;
        this.backgroundRes = backgroundRes;
        this.blocked = blocked;
        this.dailyLimit = dailyLimit;
    }

    public String getId()          { return id; }
    public String getNumber()      { return number; }
    public String getMaskedNumber(){ return maskedNumber; }
    public String getHolderName()  { return holderName; }
    public String getExpiry()      { return expiry; }
    public String getCvv()         { return cvv; }
    public String getNetwork()     { return network; }
    public String getType()        { return type; }
    public double getBalance()     { return balance; }
    public int getBackgroundRes()  { return backgroundRes; }
    public boolean isBlocked()     { return blocked; }
    public double getDailyLimit()  { return dailyLimit; }

    public void setBalance(double balance)     { this.balance = balance; }
    public void setBlocked(boolean blocked)    { this.blocked = blocked; }
    public void setDailyLimit(double limit)    { this.dailyLimit = limit; }

    @Override
    public String toString() {
        return (blocked ? "🔒 " : "") + network + " " + maskedNumber;
    }
}
