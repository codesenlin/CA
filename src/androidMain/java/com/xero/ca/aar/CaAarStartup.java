package com.xero.ca.aar;

import android.content.Context;
import android.content.res.AssetManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;

/**
 * CA AAR 的可选 Java 启动调度入口。
 *
 * <p>这个类只做「调度顺序」，不碰 Rhino/引擎/宿主实现：宿主（目前是 cadroid 的
 * ScriptManager）通过反射查找 {@code com.xero.ca.aar.CaAarStartup}，实现 {@link Host}
 * 提供「执行某个 asset / 执行某个 lazy 块」两个原语；本类按 manifest 决定
 * stdlib → core 的顺序与 lazy 的逐块顺序。没有它时宿主仍可完全走原来的
 * 「直接读 assets/script.cjs」路径，因此对旧消费者保持可选、零依赖。
 *
 * <p>调度顺序（与 {@code assets/script.manifest.json} 一致）：
 * <ol>
 *   <li>{@link #start()}：先 {@code stdlib}（若有），再 {@code core}。只发出请求，
 *       真正的编译/执行时机由宿主决定（例如 cadroid 在脚本线程编译 core 后照常执行）。</li>
 *   <li>JS 侧初始化完成、调用 {@code ScriptInterface.onModulesReady()} 之后，
 *       宿主调用 {@link #loadLazy()}；本类按 manifest 顺序逐块请求
 *       {@code host.loadLazy(asset)}，单块失败只回调 {@link Host#onError}，不影响后续块。</li>
 * </ol>
 *
 * <p>自包含约束：本类只依赖 android.jar 的 {@link Context}/{@link AssetManager} 与
 * {@code org.json}，不引用 cadroid 或任何脚本引擎的类。宿主回调的线程/异常语义由宿主
 * 自己决定；{@link #start()} 里的宿主异常会原样抛出，交给宿主做「回退默认 JS 启动」。
 *
 * <p>不保证字节码与本文件完全一致：{@code classes.jar} 由 buildAar 用 javac
 * ({@code --release 8}) 编译，字段/方法命名保持稳定。
 */
public final class CaAarStartup {

    /** 接口契约版本；宿主可在日志里记录，便于排查「AAR 与壳版本不匹配」。 */
    public static final String VERSION = "1";

    /** 反射查找用的类名，宿主侧写死同名字符串（见 cadroid 的 CaAarStartupBridge）。 */
    public static final String CLASS_NAME = "com.xero.ca.aar.CaAarStartup";

    /** manifest 资产名；缺省时按 core=script.cjs、无 lazy 处理。 */
    public static final String MANIFEST_ASSET = "script.manifest.json";

    /** manifest 缺 core 字段时的默认主脚本。 */
    public static final String DEFAULT_CORE_ASSET = "script.cjs";

    /**
     * 宿主回调：只提供原语，顺序由 {@link CaAarStartup} 决定。
     *
     * <p>{@code CaAarStartup} 用动态代理实现本接口时，方法名/参数类型必须保持稳定
     * （见 cadroid 的 CaAarStartupBridge 与 consumer 保护规则 proguard.txt）。
     */
    public interface Host {
        /**
         * 请求宿主执行一个启动资产（stdlib 或 core）。
         *
         * <p>宿主负责读取 asset、编译并按自己的启动时机执行；异常表示这一步失败，
         * 由宿主决定是否回退到默认 JS 启动。
         */
        void executeAsset(String asset) throws Exception;

        /**
         * 请求宿主执行一个 lazy chunk。
         *
         * <p>{@link #loadLazy()} 已按 manifest 顺序逐块调用；单块异常被本类捕获并
         * 转成 {@link #onError}，不会中断后续块。
         */
        void loadLazy(String asset) throws Exception;

        /**
         * lazy 调度完成。
         *
         * @param lazyLoaded 成功加载的块数（失败块只出现在 {@link #onError} 里）
         */
        void onDone(int lazyLoaded);

        /**
         * 非致命失败（目前是单个 lazy 块）。
         *
         * @param stage 失败阶段，例如 {@code lazy:split/settings-core.js}
         */
        void onError(String stage, Throwable error);
    }

    private final Host host;
    private final String coreAsset;
    private final String stdlibAsset;
    private final String[] lazyAssets;

    private boolean started;
    private boolean lazyLoaded;

    private CaAarStartup(Host host, String coreAsset, String stdlibAsset, String[] lazyAssets) {
        this.host = host;
        this.coreAsset = coreAsset;
        this.stdlibAsset = stdlibAsset;
        this.lazyAssets = lazyAssets;
    }

    /**
     * 读取 manifest 并创建调度器。
     *
     * <p>manifest 缺失/损坏时按 {@code core=script.cjs}、无 stdlib、无 lazy 处理
     * （宿主随后执行 core 若也失败，会走宿主自己的回退/报错路径）。参数非法时抛
     * {@link IllegalArgumentException}，其余情况不抛。
     */
    public static CaAarStartup create(Context context, Host host) {
        if (context == null) throw new IllegalArgumentException("context == null");
        if (host == null) throw new IllegalArgumentException("host == null");
        Manifest manifest = readManifest(context);
        return new CaAarStartup(host, manifest.core, manifest.stdlib, manifest.lazy);
    }

    /**
     * 请求宿主按 stdlib → core 顺序执行启动资产。重复调用是空操作。
     *
     * <p>本方法不关心 core 是同步执行还是被宿主排队到脚本线程；只要宿主在真正执行前
     * 抛出异常，就会原样抛给调用方。
     */
    public synchronized void start() throws Exception {
        if (started) return;
        started = true;
        if (stdlibAsset != null) host.executeAsset(stdlibAsset);
        host.executeAsset(coreAsset);
    }

    /**
     * 按 manifest 顺序逐块请求宿主加载 lazy，返回成功块数。
     *
     * <p>幂等：重复调用直接返回 0。单块失败只回调 {@link Host#onError}，继续下一块；
     * 全部结束后回调一次 {@link Host#onDone}。本方法不向调用方抛出异常
     * （反射/线程类错误除外）。
     */
    public synchronized int loadLazy() {
        if (lazyLoaded) return 0;
        lazyLoaded = true;
        int loaded = 0;
        for (int i = 0; i < lazyAssets.length; i++) {
            String asset = lazyAssets[i];
            try {
                host.loadLazy(asset);
                loaded++;
            } catch (Throwable error) {
                host.onError("lazy:" + asset, error);
            }
        }
        host.onDone(loaded);
        return loaded;
    }

    /** 主脚本 asset 名（manifest.core，缺省 script.cjs）。 */
    public String getCoreAsset() {
        return coreAsset;
    }

    /** 共享 stdlib 的 asset 名；manifest 没写时为 null。 */
    public String getStdlibAsset() {
        return stdlibAsset;
    }

    /** lazy chunk 的 asset 名快照，顺序即 manifest 顺序。 */
    public String[] getLazyAssets() {
        String[] copy = new String[lazyAssets.length];
        System.arraycopy(lazyAssets, 0, copy, 0, lazyAssets.length);
        return copy;
    }

    /** lazy chunk 数量（日志/诊断用）。 */
    public int getLazyCount() {
        return lazyAssets.length;
    }

    // ------------------------------------------------------------------
    // manifest 解析（只读 assets，不缓存跨实例状态）
    // ------------------------------------------------------------------

    private static Manifest readManifest(Context context) {
        String core = DEFAULT_CORE_ASSET;
        String stdlib = null;
        String[] lazy = new String[0];
        InputStream input = null;
        BufferedReader reader = null;
        try {
            AssetManager assets = context.getAssets();
            input = assets.open(MANIFEST_ASSET);
            reader = new BufferedReader(new InputStreamReader(input, "UTF-8"));
            StringBuilder builder = new StringBuilder();
            char[] buffer = new char[4096];
            int read;
            while ((read = reader.read(buffer)) >= 0) builder.append(buffer, 0, read);
            JSONObject json = new JSONObject(builder.toString());

            String manifestCore = json.optString("core", "");
            if (manifestCore.length() > 0) core = manifestCore;

            String manifestStdlib = json.optString("stdlib", "");
            if (manifestStdlib.length() > 0) stdlib = manifestStdlib;

            JSONArray array = json.optJSONArray("lazy");
            if (array != null && array.length() > 0) {
                String[] names = new String[array.length()];
                for (int i = 0; i < names.length; i++) names[i] = array.optString(i, "");
                lazy = names;
            }
        } catch (Throwable ignored) {
            // manifest 不存在/损坏：用默认 core、无 lazy。宿主执行 core 时仍可能失败，
            // 那条错误由宿主按自己的回退策略处理（不能在这里吞掉宿主的诊断）。
        } finally {
            closeQuietly(reader);
            closeQuietly(input);
        }
        return new Manifest(core, stdlib, lazy);
    }

    private static void closeQuietly(java.io.Closeable closeable) {
        if (closeable == null) return;
        try {
            closeable.close();
        } catch (Exception ignored) {
        }
    }

    private static final class Manifest {
        final String core;
        final String stdlib;
        final String[] lazy;

        Manifest(String core, String stdlib, String[] lazy) {
            this.core = core;
            this.stdlib = stdlib;
            this.lazy = lazy;
        }
    }
}
