package br.com.carreira.erp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.bouncycastle.asn1.x500.RDN;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x500.style.BCStyle;
import org.bouncycastle.asn1.x500.style.IETFUtils;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cert.jcajce.JcaX509CertificateHolder;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;

/** PDFs do ERP: documentos gerados pelos modelos e assinatura digital ICP-Brasil com certificado A1 (PAdES). */
final class Pdfs {
    private static final float MARGIN = 64;
    private static final float SIZE = 11.5f;
    private static final float LEADING = 16.5f;

    private Pdfs() {}

    static boolean isPdf(byte[] bytes) {
        return bytes != null && bytes.length > 4 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F';
    }

    /** Converte o texto de um documento (título + parágrafos) em PDF A4. */
    static byte[] fromText(String title, String text) {
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.TIMES_ROMAN);
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.TIMES_BOLD);
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle(title);
            info.setCreator("ERP jurídico");
            float width = PDRectangle.A4.getWidth() - 2 * MARGIN;
            List<String[]> lines = new ArrayList<>();
            for (String paragraph : text.replace("\r", "").split("\n", -1)) {
                String clean = safe(regular, paragraph);
                boolean heading = !clean.isBlank() && clean.equals(clean.toUpperCase()) && clean.length() < 90 && clean.matches(".*[A-ZÁÉÍÓÚÇ].*");
                PDType1Font font = heading ? bold : regular;
                if (clean.isBlank()) {
                    lines.add(new String[] {"", "r"});
                    continue;
                }
                StringBuilder line = new StringBuilder();
                for (String word : clean.split(" +")) {
                    String candidate = line.isEmpty() ? word : line + " " + word;
                    if (font.getStringWidth(candidate) / 1000 * SIZE > width && !line.isEmpty()) {
                        lines.add(new String[] {line.toString(), heading ? "b" : "r"});
                        line = new StringBuilder(word);
                    } else {
                        line = new StringBuilder(candidate);
                    }
                }
                lines.add(new String[] {line.toString(), heading ? "b" : "r"});
            }
            int index = 0;
            int pageNumber = 0;
            while (index < lines.size() || pageNumber == 0) {
                PDPage page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                pageNumber++;
                try (PDPageContentStream content = new PDPageContentStream(doc, page)) {
                    float y = PDRectangle.A4.getHeight() - MARGIN;
                    while (index < lines.size() && y > MARGIN + LEADING) {
                        String[] line = lines.get(index++);
                        if (!line[0].isEmpty()) {
                            content.beginText();
                            content.setFont("b".equals(line[1]) ? bold : regular, SIZE);
                            content.newLineAtOffset(MARGIN, y);
                            content.showText(line[0]);
                            content.endText();
                        }
                        y -= LEADING;
                    }
                    content.beginText();
                    content.setFont(regular, 9);
                    content.newLineAtOffset(PDRectangle.A4.getWidth() - MARGIN - 40, MARGIN / 2);
                    content.showText("Página " + pageNumber);
                    content.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Falha ao gerar o PDF", e);
        }
    }

    private static String safe(PDType1Font font, String text) {
        StringBuilder out = new StringBuilder();
        text.replace('\t', ' ').codePoints().forEach(cp -> {
            String ch = new String(Character.toChars(cp));
            try {
                font.encode(ch);
                out.append(ch);
            } catch (Exception e) {
                out.append(cp == 0x2011 || cp == 0x2212 ? "-" : "?");
            }
        });
        return out.toString();
    }

    record Signed(byte[] pdf, String signer, String document) {}

    /** Assina o PDF com o certificado A1 (.pfx/.p12). O certificado e a senha não são guardados. */
    static Signed signA1(byte[] pdf, byte[] pfx, char[] password, String reason, String location) {
        KeyStore store;
        String alias;
        try {
            store = KeyStore.getInstance("PKCS12");
            store.load(new ByteArrayInputStream(pfx), password);
            alias = Collections.list(store.aliases()).stream().filter(a -> {
                try {
                    return store.isKeyEntry(a);
                } catch (Exception e) {
                    return false;
                }
            }).findFirst().orElseThrow();
        } catch (Exception e) {
            throw Store.bad("Não foi possível abrir o certificado. Confira o arquivo .pfx e a senha.");
        }
        try {
            PrivateKey key = (PrivateKey) store.getKey(alias, password);
            Certificate[] chain = store.getCertificateChain(alias);
            X509Certificate cert = (X509Certificate) chain[0];
            cert.checkValidity();
            String cn = name(cert);
            try (PDDocument doc = Loader.loadPDF(pdf); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                PDSignature signature = new PDSignature();
                signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
                signature.setSubFilter(PDSignature.SUBFILTER_ETSI_CADES_DETACHED);
                signature.setName(cn);
                signature.setReason(reason);
                signature.setLocation(location);
                signature.setSignDate(Calendar.getInstance());
                SignatureOptions options = new SignatureOptions();
                options.setPreferredSignatureSize(32768);
                doc.addSignature(signature, content -> cms(content, key, chain), options);
                doc.saveIncremental(out);
                options.close();
                return new Signed(out.toByteArray(), cn, document(cert));
            }
        } catch (java.security.cert.CertificateExpiredException e) {
            throw Store.bad("O certificado está vencido.");
        } catch (IOException e) {
            throw Store.bad("O arquivo não é um PDF válido para assinatura.");
        } catch (Exception e) {
            throw Store.bad("Não foi possível assinar com este certificado.");
        }
    }

    private static byte[] cms(InputStream content, PrivateKey key, Certificate[] chain) throws IOException {
        try {
            CMSSignedDataGenerator generator = new CMSSignedDataGenerator();
            X509Certificate cert = (X509Certificate) chain[0];
            generator.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(new JcaDigestCalculatorProviderBuilder().build())
                .build(new JcaContentSignerBuilder("SHA256withRSA").build(key), cert));
            generator.addCertificates(new JcaCertStore(Arrays.asList(chain)));
            CMSSignedData data = generator.generate(new CMSProcessableByteArray(content.readAllBytes()), false);
            return data.getEncoded(org.bouncycastle.asn1.ASN1Encoding.DER);
        } catch (Exception e) {
            throw new IOException(e);
        }
    }

    private static String name(X509Certificate cert) throws Exception {
        X500Name subject = new JcaX509CertificateHolder(cert).getSubject();
        RDN[] cn = subject.getRDNs(BCStyle.CN);
        return cn.length == 0 ? subject.toString() : IETFUtils.valueToString(cn[0].getFirst().getValue());
    }

    /** Certificados ICP-Brasil de pessoa física trazem "NOME:CPF" no CN. */
    private static String document(X509Certificate cert) throws Exception {
        String cn = name(cert);
        int colon = cn.lastIndexOf(':');
        return colon > 0 ? cn.substring(colon + 1).replaceAll("\\D", "") : "";
    }
}
