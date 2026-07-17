package com.supermail.account;

public class MailAccountAlreadyConnectedException extends RuntimeException {
    public MailAccountAlreadyConnectedException() {
        super("该邮箱账号已连接。");
    }
}
