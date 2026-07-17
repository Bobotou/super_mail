package com.supermail.provider.imap;

import jakarta.mail.Address;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeUtility;
import java.io.UnsupportedEncodingException;
import java.util.Arrays;
import java.util.stream.Collectors;

public final class MailHeaderDecoder {
    private MailHeaderDecoder() {
    }

    public static String decodeAddresses(String value) {
        if (value == null || value.isBlank()) return "";
        try {
            return format(InternetAddress.parseHeader(value, false));
        } catch (AddressException | RuntimeException exception) {
            return decodeText(value);
        }
    }

    static String format(Address[] addresses) {
        if (addresses == null) return "";
        try {
            return Arrays.stream(addresses).map(MailHeaderDecoder::formatAddress)
                    .collect(Collectors.joining(", "));
        } catch (RuntimeException exception) {
            return Arrays.stream(addresses).map(address -> decodeText(address.toString()))
                    .collect(Collectors.joining(", "));
        }
    }

    private static String formatAddress(Address address) {
        if (!(address instanceof InternetAddress internetAddress)) return decodeText(address.toString());
        String email = internetAddress.getAddress();
        String personal = internetAddress.getPersonal();
        if (personal == null || personal.isBlank()) return email == null ? "" : email;
        return decodeText(personal) + (email == null || email.isBlank() ? "" : " <" + email + ">");
    }

    public static String decodeText(String value) {
        if (value == null) return "";
        try {
            return MimeUtility.decodeText(value);
        } catch (UnsupportedEncodingException | RuntimeException exception) {
            return value;
        }
    }
}
