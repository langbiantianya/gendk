package com.sensorsdata.analytics.sso.utils;

import com.sensorsdata.analytics.sso.utils.AddressUtil;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;
import lombok.experimental.UtilityClass;

@UtilityClass
public final class Constants {
    public static final String IP = AddressUtil.getLocalHostName();

    public static InetAddress getLocalHostLANAddress() {
        try {
            InetAddress candidateAddress = null;
            Enumeration<NetworkInterface> networkInterfaceEnumeration = NetworkInterface.getNetworkInterfaces();
            while (networkInterfaceEnumeration.hasMoreElements()) {
                NetworkInterface networkInterface = networkInterfaceEnumeration.nextElement();
                Enumeration<InetAddress> iNetAddresses = networkInterface.getInetAddresses();
                while (iNetAddresses.hasMoreElements()) {
                    InetAddress iNetAddr = iNetAddresses.nextElement();
                    if (iNetAddr.isLoopbackAddress()) continue;
                    if (iNetAddr.isSiteLocalAddress()) {
                        return iNetAddr;
                    }
                    if (candidateAddress != null) continue;
                    candidateAddress = iNetAddr;
                }
            }
            if (candidateAddress != null) {
                return candidateAddress;
            }
            return InetAddress.getLocalHost();
        }
        catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }
}
