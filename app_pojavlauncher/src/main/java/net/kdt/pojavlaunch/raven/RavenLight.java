package net.kdt.pojavlaunch.raven;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.appcompat.app.AppCompatActivity;

import com.kdt.mcgui.ProgressLayout;

import net.kdt.pojavlaunch.Architecture;
import net.kdt.pojavlaunch.BuildConfig;
import net.kdt.pojavlaunch.PojavApplication;
import net.kdt.pojavlaunch.R;
import net.kdt.pojavlaunch.Tools;
import net.kdt.pojavlaunch.modloaders.FabriclikeUtils;
import net.kdt.pojavlaunch.prefs.LauncherPreferences;
import net.kdt.pojavlaunch.utils.DownloadUtils;
import net.kdt.pojavlaunch.utils.FileUtils;
import net.kdt.pojavlaunch.value.launcherprofiles.LauncherProfiles;
import net.kdt.pojavlaunch.value.launcherprofiles.MinecraftProfile;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Raven Light: deja el juego listo para RavenMC antes de abrirlo. Lee la misma lista que el launcher de PC
 * (raven.json) y solo toca lo que puso la app: los mods que agregue el jugador se quedan.
 */
public class RavenLight {
    private static final String LISTA = "https://github.com/Zamoraxq12/RavenMC-Launcher/releases/download/datos/raven.json";
    /** Identificador fijo del perfil de RavenMC (el mismo de assets/launcher_profiles.json). */
    public static final String PERFIL = "7a1e0c5e-4d43-4c52-8a76-526176656e4c";
    private static final String TAG = "RavenLight";
    private static final String TEXTURAS = "RavenMC-texturas.zip";
    private static final String[] MARCA = {
            "servers.dat", "config/zrrotom/pantalla-inicio.json", "config/zrrotom/carga/carga.json",
            "config/zrrotom/carga/logo.png", "config/zrrotom/carga/fondo.png", "config/zrrotom/carga/titulo.png",
            "config/zrrotom/carga/menu_logo.png", "config/zrrotom/carga/servidor.png",
            "config/zrrotom/carga/icono_16.png", "config/zrrotom/carga/icono_32.png", "config/zrrotom/carga/icono_48.png",
            "config/zrrotom/carga/icono_64.png", "config/zrrotom/carga/icono_128.png", "config/zrrotom/carga/icono_256.png"
    };

    /** Huella de los botones que traían la 0.1.2 y la 0.1.3. */
    private static final String BOTONES_013 = "a4257e72fa1227022aba14422883d0d143cf48d6";
    /** Huella de los botones que traían la 0.1.0 y la 0.1.1. */
    private static final String BOTONES_011 = "bb1d3ef153753d122f8dfd63bd364dc3ea35f146";

    /** true cuando ya se revisó todo y el siguiente JUGAR abre el juego. */
    private static boolean sListo = false;

    static class Archivo { String archivo, url, sha1; }

    static class Lista {
        String minecraft, fabric;
        List<Archivo> mods = new ArrayList<>();
        List<String> modsLight = new ArrayList<>();
        List<Archivo> modsLightExtra = new ArrayList<>();
        Archivo texturas;
    }

    public static boolean esElPerfil() {
        return PERFIL.equals(LauncherPreferences.DEFAULT_PREF.getString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, ""));
    }

    /** Elige el perfil de RavenMC (y lo crea si falta). */
    public static void elegirPerfil() {
        LauncherProfiles.load();
        Map<String, MinecraftProfile> perfiles = LauncherProfiles.mainProfileJson.profiles;
        if (!perfiles.containsKey(PERFIL)) {
            MinecraftProfile perfil = new MinecraftProfile();
            perfil.name = "RavenMC";
            perfil.lastVersionId = "1.21.1";
            perfiles.put(PERFIL, perfil);
            LauncherProfiles.write();
        }
        LauncherPreferences.DEFAULT_PREF.edit().putString(LauncherPreferences.PREF_KEY_CURRENT_PROFILE, PERFIL).apply();
    }

    /** @return true si ya se puede abrir el juego; si no, lo prepara y llama a {@code alTerminar} en la pantalla. */
    public static boolean listo(AppCompatActivity activity, Runnable alTerminar) {
        if (sListo) {
            sListo = false; // la próxima vez se vuelve a mirar si hay cambios
            return true;
        }
        final Context ctx = activity.getApplicationContext();
        ProgressLayout.setProgress(ProgressLayout.INSTALL_MODPACK, 0, R.string.raven_preparando);
        PojavApplication.sExecutorService.execute(() -> {
            try {
                preparar(ctx);
                ProgressLayout.clearProgress(ProgressLayout.INSTALL_MODPACK);
                Tools.runOnUiThread(() -> {
                    sListo = true;
                    alTerminar.run();
                });
            } catch (Exception e) {
                Log.e(TAG, "No se pudo preparar Raven Light", e);
                ProgressLayout.clearProgress(ProgressLayout.INSTALL_MODPACK);
                Tools.showErrorRemote(ctx, R.string.raven_error, e);
            }
        });
        return false;
    }

    private static void preparar(Context ctx) throws IOException {
        File juego = new File(Tools.DIR_GAME_NEW);
        FileUtils.ensureDirectory(juego);
        SharedPreferences marcas = ctx.getSharedPreferences("raven", Context.MODE_PRIVATE);
        for (String nombre : MARCA) {
            File destino = new File(juego, nombre);
            FileUtils.ensureParentDirectory(destino);
            // servers.dat solo la primera vez: el jugador puede agregar los suyos.
            Tools.copyAssetFile(ctx, "raven/" + nombre, destino.getParent(), !nombre.equals("servers.dat"));
        }

        pasarDeLa011(ctx, juego, marcas);
        ponerTexturasIncluidas(ctx, juego, marcas);
        sinNavegador(juego);

        Lista lista;
        try {
            String texto = DownloadUtils.downloadString(LISTA);
            lista = Tools.GLOBAL_GSON.fromJson(texto, Lista.class);
            if (lista == null || lista.minecraft == null || lista.fabric == null || lista.modsLight.isEmpty())
                throw new IOException("La lista de mods llegó incompleta");
        } catch (IOException e) {
            // Sin internet, o con GitHub caído, se abre con lo que ya había.
            if (marcas.getBoolean("instalado", false)) return;
            throw e;
        }

        String version = ponerFabric(lista);
        ponerMods(new File(juego, "mods"), lista);
        ponerTexturas(juego, lista.texturas, marcas);

        LauncherProfiles.load();
        MinecraftProfile perfil = LauncherProfiles.mainProfileJson.profiles.get(PERFIL);
        if (perfil == null) throw new IOException("Falta el perfil de RavenMC");
        perfil.lastVersionId = version;
        // Los emuladores de PC cierran Java al arrancar si usa AVX.
        if (perfil.javaArgs == null && Tools.DEVICE_ARCHITECTURE == Architecture.ARCH_X86_64)
            perfil.javaArgs = "-XX:UseAVX=0 -XX:+UseSerialGC";
        LauncherProfiles.write();
        marcas.edit().putBoolean("instalado", true).apply();
    }

    /** Quien probó la 0.1.0 o la 0.1.1 recibe los botones en español y el menú más chico, si no los había cambiado. */
    private static void pasarDeLa011(Context ctx, File juego, SharedPreferences marcas) throws IOException {
        File botones = new File(Tools.CTRLDEF_FILE);
        if (botones.isFile() && (Tools.compareSHA1(botones, BOTONES_011) || Tools.compareSHA1(botones, BOTONES_013)))
            Tools.copyAssetFile(ctx, "default.json", botones.getParent(), true);
        if (!marcas.getBoolean("v015", false)) {
            // Hasta la 0.1.4 quedaba apagado en pantallas de menos de 1080, y en BlueStacks el juego salía negro.
            LauncherPreferences.DEFAULT_PREF.edit().putBoolean("alternate_surface", true).commit();
            LauncherPreferences.PREF_USE_ALTERNATE_SURFACE = true;
            marcas.edit().putBoolean("v015", true).apply();
        }
        if (marcas.getBoolean("v013", false)) return;
        File opciones = new File(juego, "options.txt");
        if (opciones.isFile()) {
            String texto = Tools.read(opciones.getAbsolutePath());
            if (texto.contains("guiScale:0")) Tools.write(opciones.getAbsolutePath(), texto.replace("guiScale:0", "guiScale:2"));
        }
        // Quien aceptó las texturas al entrar las tenía apuntadas como "sí" y el servidor lo sacaba.
        Tools.copyAssetFile(ctx, "raven/servers.dat", juego.getAbsolutePath(), true);
        marcas.edit().putBoolean("v013", true).apply();
    }

    /** El navegador que trae el pad (MCEF) es de PC: aquí no arranca, y baja más de 300 MB. */
    private static void sinNavegador(File juego) throws IOException {
        File ajustes = new File(juego, "config/mcef/mcef.properties");
        FileUtils.ensureParentDirectory(ajustes);
        Tools.write(ajustes.getAbsolutePath(), "skip-download=true\nuse-cache=true\nuser-agent=null\n"
                + "download-mirror=https\\://mcef-download.cinemamod.com\n");
        org.apache.commons.io.FileUtils.deleteQuietly(new File(juego, "mods/mcef-libraries"));
    }

    private static String ponerFabric(Lista lista) throws IOException {
        String id = "fabric-loader-" + lista.fabric + "-" + lista.minecraft;
        File json = new File(Tools.DIR_HOME_VERSION, id + "/" + id + ".json");
        if (json.length() == 0) {
            String texto = DownloadUtils.downloadString(FabriclikeUtils.FABRIC_UTILS.createJsonDownloadUrl(lista.minecraft, lista.fabric));
            FileUtils.ensureParentDirectory(json);
            Tools.write(json.getAbsolutePath(), texto);
        }
        return id;
    }

    private static void ponerMods(File carpeta, Lista lista) throws IOException {
        Set<String> light = new HashSet<>(lista.modsLight);
        List<Archivo> bajar = new ArrayList<>(lista.modsLightExtra);
        Map<String, Archivo> todos = new HashMap<>();
        for (Archivo mod : lista.mods) {
            todos.put(mod.archivo, mod);
            if (light.contains(mod.archivo)) bajar.add(mod);
        }
        FileUtils.ensureDirectory(carpeta);
        Set<String> quedan = new HashSet<>();
        for (Archivo mod : bajar) {
            revisarNombre(mod.archivo, ".jar");
            quedan.add(mod.archivo);
        }
        // Quita solo lo que puso la app y ya no está en la lista.
        File puestos = new File(carpeta, ".ravenlauncher");
        if (puestos.isFile()) {
            for (String viejo : Tools.read(puestos.getAbsolutePath()).split("\n")) {
                viejo = viejo.trim();
                if (viejo.isEmpty() || viejo.contains("/") || viejo.contains("\\") || quedan.contains(viejo)) continue;
                File sobra = new File(carpeta, viejo);
                if (sobra.isFile() && !sobra.delete()) throw new IOException("No se pudo quitar " + viejo);
            }
        }
        int n = 0;
        for (Archivo mod : bajar) bajar(mod, new File(carpeta, mod.archivo), ++n, bajar.size());
        List<String> nombres = new ArrayList<>(quedan);
        Collections.sort(nombres);
        StringBuilder texto = new StringBuilder();
        for (String nombre : nombres) texto.append(nombre).append('\n');
        Tools.write(puestos.getAbsolutePath(), texto.toString());
    }

    /** Las texturas que ya vienen dentro de la app. Una copia compilada sin ellas simplemente no las pone. */
    private static void ponerTexturasIncluidas(Context ctx, File juego, SharedPreferences marcas) throws IOException {
        File destino = new File(juego, "resourcepacks/" + TEXTURAS);
        int version = BuildConfig.VERSION_CODE;
        if (!destino.isFile() || marcas.getInt("texturasDeLaApp", 0) != version) {
            FileUtils.ensureParentDirectory(destino);
            try {
                Tools.copyAssetFile(ctx, "raven/" + TEXTURAS, destino.getParent(), true);
            } catch (FileNotFoundException e) {
                Log.w(TAG, "Esta copia de la app no trae las texturas");
                return;
            }
            marcas.edit().putInt("texturasDeLaApp", version).apply();
        }
        activarTexturas(juego, TEXTURAS, marcas);
    }

    /** Las texturas del servidor van puestas de antes: si llegan al entrar, el juego se recarga entero. */
    private static void ponerTexturas(File juego, Archivo texturas, SharedPreferences marcas) throws IOException {
        if (texturas == null || texturas.archivo == null) return;
        revisarNombre(texturas.archivo, ".zip");
        bajar(texturas, new File(juego, "resourcepacks/" + texturas.archivo), 1, 1);
        activarTexturas(juego, texturas.archivo, marcas);
    }

    private static void activarTexturas(File juego, String archivo, SharedPreferences marcas) throws IOException {
        if (archivo.equals(marcas.getString("texturas", null))) return; // si el jugador las quitó, se respeta
        File opciones = new File(juego, "options.txt");
        String texto = opciones.isFile() ? Tools.read(opciones.getAbsolutePath()) : "";
        Tools.write(opciones.getAbsolutePath(), conTexturas(texto, archivo));
        marcas.edit().putString("texturas", archivo).apply();
    }

    static String conTexturas(String opciones, String archivo) {
        String entrada = "\"file/" + archivo + "\"";
        StringBuilder salida = new StringBuilder();
        boolean puesta = false;
        for (String linea : opciones.split("\n")) {
            linea = linea.trim();
            if (linea.isEmpty()) continue;
            if (linea.startsWith("resourcePacks:")) {
                puesta = true;
                if (!linea.contains(entrada)) {
                    int fin = linea.lastIndexOf(']');
                    String antes = fin < 0 ? "resourcePacks:[" : linea.substring(0, fin);
                    linea = antes + (antes.endsWith("[") ? "" : ",") + entrada + "]";
                }
            }
            salida.append(linea).append('\n');
        }
        if (!puesta) salida.append("resourcePacks:[").append(entrada).append("]\n");
        return salida.toString();
    }

    private static void revisarNombre(String nombre, String fin) throws IOException {
        if (nombre == null || nombre.contains("/") || nombre.contains("\\") || !nombre.endsWith(fin))
            throw new IOException("Nombre raro en la lista: " + nombre);
    }

    private static void bajar(Archivo que, File destino, int n, int total) throws IOException {
        if (que.sha1 == null) throw new IOException("Falta la huella de " + que.archivo);
        String url = new URL(new URL(LISTA), que.url).toString();
        ProgressLayout.setProgress(ProgressLayout.INSTALL_MODPACK, 100 * (n - 1) / total, R.string.raven_bajando, n, total);
        DownloadUtils.ensureSha1(destino, que.sha1, () -> {
            DownloadUtils.downloadFileMonitored(url, destino, null, (va, de) -> ProgressLayout.setProgress(
                    ProgressLayout.INSTALL_MODPACK,
                    (int) (100 * ((n - 1) + (de > 0 ? (double) va / de : 0)) / total), R.string.raven_bajando, n, total));
            return null;
        });
    }
}
