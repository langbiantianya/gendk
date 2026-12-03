package com.sensorsdata.analytics.sso.utils;

public class UrlUtil {
    private static final String DEFAULT_PATH = "/";
    private String protocol = "http";
    private String host = "";
    private String path = "/";
    private String query = "";
    private String ref = "";

    public UrlUtil(String successUrl, String defaultProjectName) {
        if (successUrl != null && !successUrl.isEmpty()) {
            this.setUrlUtil(successUrl);
        }
        if (defaultProjectName != null && !defaultProjectName.isEmpty()) {
            this.addQuery("project", defaultProjectName);
        }
    }

    public UrlUtil(String successUrl) {
        if (successUrl != null && !successUrl.isEmpty()) {
            this.setUrlUtil(successUrl);
        }
    }

    void setUrlUtil(String url) {
        String tmp = "";
        String[] array = url.split("://");
        if (array.length > 1) {
            this.protocol = array[0].isEmpty() ? this.protocol : array[0];
            tmp = array[1];
        } else {
            tmp = array[0];
        }
        array = tmp.split("#");
        if (array.length > 1) {
            this.ref = array[1].isEmpty() ? this.ref : "#" + array[1];
            tmp = array[0];
        } else {
            tmp = array[0];
        }
        if (tmp.contains(DEFAULT_PATH)) {
            array = tmp.split(DEFAULT_PATH, 2);
            if (array.length > 1) {
                this.host = array[0].isEmpty() ? this.host : "://" + array[0];
                tmp = array[1];
            } else {
                tmp = array[0];
            }
            array = tmp.split("\\?");
            if (array.length > 1) {
                this.path = array[0].isEmpty() ? this.path : DEFAULT_PATH + array[0];
                this.query = array[1].isEmpty() ? this.query : "?" + array[1];
            } else {
                this.path = array[0].isEmpty() ? this.path : DEFAULT_PATH + array[0];
            }
        } else {
            array = tmp.split("\\?");
            if (array.length > 1) {
                this.host = array[0].isEmpty() ? this.host : "://" + array[0];
                this.query = array[1].isEmpty() ? this.query : "?" + array[1];
            } else {
                this.host = array[0].isEmpty() ? this.host : "://" + array[0];
            }
        }
    }

    void addQuery(String key, String value) {
        this.query = this.query.isEmpty() ? "?" + key + "=" + value : this.query + "&" + key + "=" + value;
    }

    public String toString() {
        if (this.host.isEmpty()) {
            return this.path + this.query + this.ref;
        }
        return this.protocol + this.host + this.path + this.query + this.ref;
    }
}
