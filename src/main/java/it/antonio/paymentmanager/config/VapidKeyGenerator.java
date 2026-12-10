package it.antonio.paymentmanager.config;

import org.bouncycastle.jce.ECNamedCurveTable;
import org.bouncycastle.jce.interfaces.ECPrivateKey;
import org.bouncycastle.jce.interfaces.ECPublicKey;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.jce.spec.ECNamedCurveParameterSpec;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Security;
import java.util.Base64;

/**
 * Utility eseguibile una tantum per generare una coppia di chiavi VAPID (Web Push).
 * Esecuzione:
 *   ./mvnw test-compile exec:java -Dexec.mainClass=it.antonio.paymentmanager.config.VapidKeyGenerator
 */
public class VapidKeyGenerator {
    public static void main(String[] args) throws Exception {
        Security.addProvider(new BouncyCastleProvider());
        ECNamedCurveParameterSpec spec = ECNamedCurveTable.getParameterSpec("prime256v1");
        KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("ECDH", BouncyCastleProvider.PROVIDER_NAME);
        keyPairGenerator.initialize(spec);
        KeyPair keyPair = keyPairGenerator.generateKeyPair();

        ECPublicKey publicKey = (ECPublicKey) keyPair.getPublic();
        ECPrivateKey privateKey = (ECPrivateKey) keyPair.getPrivate();

        byte[] rawPublic = publicKey.getQ().getEncoded(false);
        byte[] rawPrivate = privateKey.getD().toByteArray();
        // Normalizza la chiave privata a esattamente 32 byte unsigned
        byte[] private32 = new byte[32];
        if (rawPrivate.length > 32) {
            System.arraycopy(rawPrivate, rawPrivate.length - 32, private32, 0, 32);
        } else {
            System.arraycopy(rawPrivate, 0, private32, 32 - rawPrivate.length, rawPrivate.length);
        }

        String pub = Base64.getUrlEncoder().withoutPadding().encodeToString(rawPublic);
        String priv = Base64.getUrlEncoder().withoutPadding().encodeToString(private32);

        System.out.println("VAPID_PUBLIC_KEY=" + pub);
        System.out.println("VAPID_PRIVATE_KEY=" + priv);
    }
}
