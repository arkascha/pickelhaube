package org.rustygnome.pickelhaube.tr064

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.rustygnome.pickelhaube.platform.formatDateTime
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** The app's own certificate reader (for iOS) reads certificates as Android does. */
class X509Test {

    private fun cert(pem: String) = CertificateFactory.getInstance("X.509")
        .generateCertificate(pem.trimIndent().byteInputStream()) as X509Certificate

    private fun assertReadAsAndroid(pem: String) {
        val cert = cert(pem)
        assertEquals(CertificateInfo.from(cert), X509.describe(cert.encoded, System.currentTimeMillis(), ::formatDateTime))
    }

    @Test
    fun `reads an RSA certificate as Android does`() = assertReadAsAndroid(FRITZ_BOX)

    @Test
    fun `reads an EC certificate with a long subject and all kinds of alternative names`() = assertReadAsAndroid(EC)

    @Test
    fun `escapes names as RFC 2253 wants`() = assertReadAsAndroid(ESCAPED)

    @Test
    fun `reads nothing from what is no certificate`() {
        assertNull(X509.describe(byteArrayOf(0x30, 0x03, 1, 2, 3), 0) { "" })
        assertNull(X509.describe(ByteArray(0), 0) { "" })
    }

    private companion object {
        // Self-signed, CN=fritz.box, SAN fritz.box / 192.168.178.1 (as in CertificateTrustTest).
        const val FRITZ_BOX = """
            -----BEGIN CERTIFICATE-----
            MIIC5zCCAc+gAwIBAgIIMsS9MDUqBKgwDQYJKoZIhvcNAQEMBQAwFDESMBAGA1UE
            AxMJZnJpdHouYm94MB4XDTI2MTAxODE3MzcyOFoXDTM2MTAxNTE3MzcyOFowFDES
            MBAGA1UEAxMJZnJpdHouYm94MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKC
            AQEAzJDVAbgW60sqgdBLnLM+wlEKESWATXsXuem2LGaZDlmJhuf3dPmpCnEwkGpt
            4Heuapc3qMFxCJPYjKwBRAoUhO8S3Kc6Wc9rk9TW0EqsZ6dxUUwjzkx10eJOv1iS
            m4uX0wCardLYO5EKWrxlCdwwa6ULf7EGIou0NhLvnaPWL+tpjiabhocn1cmvmD7V
            jvp4ZTl45gJBQ5pMsVvs/p86auLUT1/tmyyLt2jxmnj4sETC1H3oBdmOXBjFDm27
            b/Vz8x0l8SeOiYxW9L1Qrj8V3DK5rHE9xjXw3zq+dGwd6jM5w47+cu1WSzME/c1b
            ovJZzMW4O15Mh5vO51+fcRpPwQIDAQABoz0wOzAdBgNVHQ4EFgQUEzH6qWH6NCbM
            ptJbac4lZsGjm6YwGgYDVR0RBBMwEYIJZnJpdHouYm94hwTAqLIBMA0GCSqGSIb3
            DQEBDAUAA4IBAQDHlwnTrbM3dlj+NuChmMvUBqg9rXW4ArekeeC/w06cAeRCeeOc
            M5ogVcHyaRPM9mjLKPaECkpqXSljKOPI/XH4wuYENOtbMtVpjWgNzTifEkRutTYv
            2eqRNwh9ocqzUBT222n1Imd4uFkp1kwtmXD0hPewX3GlAg5iwuEDwzU7t39zivtQ
            zMMpJhBbXcPbbeofVqnDVBiqcJwvFGQLGhn730IzVC4UpKGIPgWg0AcNGoDWrnkD
            RjSI8t20/xYTqL8+BRr0NLJk/znMbLMQFPuBVTXk1zL85fJgwIZE3oKdDXNXvXUm
            /VBf0q76N+9etOxExBqdBthT55SxHXZqFncv
            -----END CERTIFICATE-----
        """

        // EC P-256, signed with SHA-384; C, ST, O "Müller, Söhne & Co", OU, emailAddress; SANs of every kind.
        const val EC = """
            -----BEGIN CERTIFICATE-----
            MIIChzCCAiygAwIBAgIUag2a6v+JEdiDpxb2l+fmjN7ZPxgwCgYIKoZIzj0EAwMw
            bDELMAkGA1UEBhMCREUxDzANBgNVBAgMBkJlcmxpbjEdMBsGA1UECgwUTcO8bGxl
            ciwgU8O2aG5lICYgQ28xDTALBgNVBAsMBEhvbWUxHjAcBgkqhkiG9w0BCQEWD2Fk
            bWluQGZyaXR6LmJveDAeFw0yNjExMjgxNjMzNDlaFw0zNjExMjUxNjMzNDlaMGwx
            CzAJBgNVBAYTAkRFMQ8wDQYDVQQIDAZCZXJsaW4xHTAbBgNVBAoMFE3DvGxsZXIs
            IFPDtmhuZSAmIENvMQ0wCwYDVQQLDARIb21lMR4wHAYJKoZIhvcNAQkBFg9hZG1p
            bkBmcml0ei5ib3gwWTATBgcqhkjOPQIBBggqhkjOPQMBBwNCAATtSrXLh/1fFtHA
            UmkI/acuL8P6E16UNWCeCUFe+YDKRxq7NCFqecpKocxUFJzX5W0iMF08u+F2bMoT
            mBft7bYRo4GrMIGoMB0GA1UdDgQWBBRmTdrwzTgmwbDMJjolGDgeH9TUDDAfBgNV
            HSMEGDAWgBRmTdrwzTgmwbDMJjolGDgeH9TUDDAPBgNVHRMBAf8EBTADAQH/MFUG
            A1UdEQROMEyCCWZyaXR6LmJveIILbXlmcml0ei5uZXSHBMCosgGHEP0AAAAAAAAA
            AAAAAAAAAAGBBmFAYi5kZYYSaHR0cHM6Ly9mcml0ei5ib3gvMAoGCCqGSM49BAMD
            A0kAMEYCIQCOsQHISIzNHVKatv5mPMXfFhad/acXoy+IHeep/RG2kgIhAMHkdRLn
            T0sqSOoRfjuDoddoGnGYw16XhLknTBkw1Llh
            -----END CERTIFICATE-----
        """

        // RSA 3072, CN " spaced #name " (to be escaped at both ends), O=Box.
        const val ESCAPED = """
            -----BEGIN CERTIFICATE-----
            MIIELzCCApegAwIBAgIURK6YyIVdeGDnz0xc2kMxNFUR8nUwDQYJKoZIhvcNAQEL
            BQAwJzEXMBUGA1UEAwwOIHNwYWNlZCAjbmFtZSAxDDAKBgNVBAoMA0JveDAeFw0y
            NjExMjgxNjMzNDlaFw0yNjEyMjgxNjMzNDlaMCcxFzAVBgNVBAMMDiBzcGFjZWQg
            I25hbWUgMQwwCgYDVQQKDANCb3gwggGiMA0GCSqGSIb3DQEBAQUAA4IBjwAwggGK
            AoIBgQDx4jH3R2PI3LDFeJ/qpfu/sl5Z5z1t/IdPemhTHF+FW6r4H0X77CF74FWu
            8Z9EVf1o35Vqrx6RHW5MQs1FQLGCWcWrc8By10aB7tMOOlgra9hNlsLJ1EKx5An5
            UQzynzKs6jmLsAT4dMY0GPZ7oI/5PgS1UArGJnpP04tTKSXJBLdBhHSn13X1k2Xd
            OkizZvjENq8KNooH2OHefQQGfO0G+uW11UsPzEmpSNcp5mF+PfIp5q7HsjNwnTQX
            ayGdeoDwA/BxmbSIHwNwws2IEiqgiHFCtHn0PJcJLIoSaiW3+DXS0TLCOmNqARka
            x7D2HazyI7gEBo2sRf0THXiIt0iffSWeToKVuDvHCvmJgdZPbI2LXvfNupGqBkYF
            6QXzFEy+GtdAlo6fajzfkM/TqC0i0EBYZo23Xrc0gZcTQsP61acLgJSgcV5tyoIC
            NwX4WgqQcVsJEBeA0lSbvk65uno3L/Q6me4jGjyyRxVBcgDHCmP/f/FfdjdcohhJ
            tTHpfb0CAwEAAaNTMFEwHQYDVR0OBBYEFHnWbulWME/l7zj8nnhm7upGQpR2MB8G
            A1UdIwQYMBaAFHnWbulWME/l7zj8nnhm7upGQpR2MA8GA1UdEwEB/wQFMAMBAf8w
            DQYJKoZIhvcNAQELBQADggGBAMuzjzMq113rIDFunTtxZ0xwqtTy/3PTJ/TDcnp7
            mqfWp/G6kfTbJv1vtjyJP3QxlhNMlApep3NR7CKoFZjQWgLsH/pSMgodZKqOmnKt
            KH4KUxjMgAA0/RVM/5MMPqoBwFuKnV5BXDjYX3F+1LHX2T5GiyQWuKBsBISvDTot
            EECqL1mSeI4rl4EIGiLqvytSow97yAFRwDXVNcs9oXo21O8zn7POFY7s8Rk1gXq1
            nbiFTPaZ/8qIkWEq3mECzB7GjNKadQTm2Ofxu9bbdWC4urwZLqyUbUEJEc5H8T5E
            YlRiAKfXpKB6Wpz3WaLyAArBYDJP1tC7AkhMt5GXhq3eQVfbdd1gUcK4i5JJo09N
            WN+5JQXBIuzvmEhKtL5vLZojQ5lL94uD22tnGRvGxVCzLE2pCVU948UziiKoqJts
            /rNIxCCT/DD2RTPhw+iAvQ5+Nx8A8G8tp0lTdTEpMyqRrHdA2srI8F8PPmbpEZKq
            erE6nTlR5fhTaBL10wPQonO3ng==
            -----END CERTIFICATE-----
        """
    }
}
