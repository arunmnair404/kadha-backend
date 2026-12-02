package com.kadha.store.domain;

import jakarta.persistence.*;

// Key and JSON value pairs: "settings" (sale, gift wrap, coupons, delivery) and "page:<slug>" (policy pages).
@Entity
@Table(name = "site_settings")
public class SiteSetting {

    @Id
    @Column(name = "setting_key", length = 60)
    private String settingKey;

    @Column(name = "setting_value", length = 20000)
    private String settingValue;

    public SiteSetting() {}
    public SiteSetting(String settingKey, String settingValue) {
        this.settingKey = settingKey;
        this.settingValue = settingValue;
    }

    public String getSettingKey() { return settingKey; }
    public void setSettingKey(String settingKey) { this.settingKey = settingKey; }
    public String getSettingValue() { return settingValue; }
    public void setSettingValue(String settingValue) { this.settingValue = settingValue; }
}
