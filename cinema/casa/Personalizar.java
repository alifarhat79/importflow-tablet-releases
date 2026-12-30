import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.zip.*;

public class Personalizar {
    static String quote(String s) {
        StringBuilder out=new StringBuilder("\"");
        for(char c:s.toCharArray()){
            if(c=='"'||c=='\\')out.append('\\').append(c);
            else if(c<32)out.append(String.format("\\u%04x",(int)c));
            else out.append(c);
        }
        return out.append('"').toString();
    }
    static void require(boolean ok) throws IOException {if(!ok)throw new IOException("Fallo de verificacion del paquete");}
    public static void main(String[] args)throws Exception{
        boolean test=args.length==1&&args[0].equals("--selftest");
        String u,p;
        if(test){u="fixture";p=UUID.randomUUID().toString()+"é#&\\";}
        else{
            Console con=System.console();
            if(con==null)throw new IOException("Abre Crear-APK.cmd desde Windows.");
            con.printf("La clave se podra extraer del APK. Usa una cuenta de solo lectura. No lo compartas.%n");
            u=con.readLine("Usuario SMB: ").trim();
            char[] key=con.readPassword("Contrasena del SSD: ");
            p=new String(key);Arrays.fill(key,'\0');
            if(u.isEmpty()||p.isEmpty())throw new IOException("Faltan datos.");
        }
        byte[] config=("{\"user\":"+quote(u)+",\"password\":"+quote(p)+"}").getBytes(StandardCharsets.UTF_8);
        require(config.length<=16384);
        Path out=Path.of(test?"prueba.apk":"AliCinema-Casa-1.4.apk").toAbsolutePath();
        if(Files.exists(out))throw new IOException("Ya existe el APK. Muevelo antes de continuar.");
        Path work=Files.createTempDirectory(out.getParent(),".generando-");
        Path keyfile=work.resolve("local.p12"), signed=work.resolve("signed.apk"), temp=work.resolve("local.zip");
        String pin=UUID.randomUUID().toString();
        try{
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(ZipFile z=new ZipFile("base.bin"); ZipOutputStream dest=new ZipOutputStream(bytes)){
                require(z.getEntry("assets/home.json")==null);
                for(ZipEntry old:Collections.list(z.entries())){
                    String name=old.getName();
                    if(old.isDirectory()||name.matches("(?i)META-INF/([^/]+\\.(SF|RSA|DSA|EC)|MANIFEST.MF)"))continue;
                    ZipEntry entry=new ZipEntry(name);
                    if(old.getMethod()==ZipEntry.STORED){
                        entry.setMethod(ZipEntry.STORED);entry.setSize(old.getSize());entry.setCrc(old.getCrc());
                        int offset=bytes.size()+30+name.getBytes(StandardCharsets.UTF_8).length;
                        int padding=(4-offset%4)%4;
                        if(padding>0){
                            byte[] extra=new byte[padding+4];extra[0]=(byte)0xfe;extra[1]=(byte)0xca;extra[2]=(byte)padding;
                            entry.setExtra(extra);
                        }
                    }
                    dest.putNextEntry(entry);
                    try(InputStream in=z.getInputStream(old)){in.transferTo(dest);}
                    dest.closeEntry();
                }
                dest.putNextEntry(new ZipEntry("assets/home.json"));dest.write(config);dest.closeEntry();
            }
            Files.write(temp,bytes.toByteArray());
            String exe=System.getProperty("os.name").startsWith("Windows")?"keytool.exe":"keytool";
            ProcessBuilder pb=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin",exe).toString(),"-genkeypair","-alias","home","-keyalg","RSA","-keysize","2048","-validity","9000","-keystore",keyfile.toString(),"-storetype","PKCS12","-storepass:env","SIGN_LOCAL","-dname","CN=Ali Cinema Casa","-noprompt");
            pb.environment().put("SIGN_LOCAL",pin);
            require(pb.inheritIO().start().waitFor()==0);
            KeyStore store=KeyStore.getInstance("PKCS12");
            try(InputStream in=Files.newInputStream(keyfile)){store.load(in,pin.toCharArray());}
            var signer=new ApkSigner.SignerConfig.Builder("HOME",(PrivateKey)store.getKey("home",pin.toCharArray()),List.of((X509Certificate)store.getCertificate("home"))).build();
            new ApkSigner.Builder(List.of(signer)).setInputApk(temp.toFile()).setOutputApk(signed.toFile())
                .setV1SigningEnabled(false).setV2SigningEnabled(true).setV3SigningEnabled(true).setV4SigningEnabled(false).build().sign();
            var result=new ApkVerifier.Builder(signed.toFile()).build().verify();
            require(result.isVerified()&&result.isVerifiedUsingV2Scheme());
            try(ZipFile z=new ZipFile(signed.toFile());InputStream in=z.getInputStream(z.getEntry("assets/home.json"))){
                require(Arrays.equals(config,in.readAllBytes()));
            }
            Files.move(signed,out);
            System.out.println("APK verificado: "+out);
        }finally{
            for(Path file:List.of(keyfile,temp,signed,work))Files.deleteIfExists(file);
        }
    }
}