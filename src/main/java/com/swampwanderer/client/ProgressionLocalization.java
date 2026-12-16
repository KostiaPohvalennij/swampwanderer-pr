package com.swampwanderer.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.swampwanderer.SwampWandererMod;
import com.swampwanderer.compat.EpicFightSkillBridge.ActiveSkillView;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.IllegalFormatException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads bundled Ukrainian translations for Swamp Wanderer, Epic Fight, and Weapons of Miracles
 * so skill names, descriptions, and progression UI remain Ukrainian even when the global
 * Minecraft language setting is en_us.
 */
public final class ProgressionLocalization {
    private static final Logger LOGGER = LoggerFactory.getLogger(ProgressionLocalization.class);
    private static final Gson GSON = new Gson();
    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {}.getType();
    private static final Pattern FORMAT_PATTERN =
        Pattern.compile("%(?:(\\d+)\\$)?([-#+ 0,(<]*)?(\\d+)?(?:\\.\\d+)?([a-zA-Z%])");

    private static volatile Map<String, String> ukTranslations;

    private ProgressionLocalization() {}

    public static MutableComponent tr(String key, Object... args) {
        if (key == null) {
            return Component.empty();
        }
        String template = getUkMap().get(key);
        if (template != null) {
            return formatTemplate(template, Style.EMPTY, args);
        }
        return Component.translatable(key, args);
    }

    public static MutableComponent toUkrainian(Component input) {
        if (input == null) {
            return Component.empty();
        }
        Map<String, String> ukMap = getUkMap();
        MutableComponent out;

        if (input.getContents() instanceof TranslatableContents tc) {
            String template = ukMap.get(tc.getKey());
            if (template != null) {
                out = formatTemplate(template, input.getStyle(), tc.getArgs());
            } else {
                Object[] oldArgs = tc.getArgs();
                Object[] newArgs = new Object[oldArgs.length];
                for (int i = 0; i < oldArgs.length; i++) {
                    newArgs[i] = oldArgs[i] instanceof Component c ? toUkrainian(c) : oldArgs[i];
                }
                out = Component.translatable(tc.getKey(), newArgs).withStyle(input.getStyle());
            }
        } else if (input.getContents() instanceof PlainTextContents.LiteralContents lit) {
            out = Component.literal(lit.text()).withStyle(input.getStyle());
        } else {
            out = input.plainCopy().withStyle(input.getStyle());
        }

        for (Component sibling : input.getSiblings()) {
            out.append(toUkrainian(sibling));
        }
        return out;
    }

    public static List<ActiveSkillView> localizeActiveSkills(List<ActiveSkillView> views) {
        if (views == null || views.isEmpty()) {
            return List.of();
        }
        List<ActiveSkillView> out = new ArrayList<>(views.size());
        for (ActiveSkillView view : views) {
            out.add(new ActiveSkillView(
                view.id(),
                view.categoryKey(),
                tr("category.swampwanderer." + view.categoryKey()),
                toUkrainian(view.displayName()),
                toUkrainian(view.description()),
                view.accentColor(),
                view.texture(),
                view.priorSkillId()
            ));
        }
        out.sort(Comparator.comparingInt((ActiveSkillView v) -> categoryOrder(v.categoryKey()))
            .thenComparing(v -> v.displayName().getString(), String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    private static int categoryOrder(String key) {
        return switch (key) {
            case "dodge" -> 0;
            case "guard" -> 1;
            case "mover" -> 2;
            case "identity" -> 3;
            default -> 9;
        };
    }

    private static MutableComponent formatTemplate(String template, Style baseStyle, Object[] args) {
        MutableComponent result = Component.empty().withStyle(baseStyle);
        Matcher matcher = FORMAT_PATTERN.matcher(template);
        int cursor = 0;
        int nextArgIndex = 0;

        while (matcher.find()) {
            if (matcher.start() > cursor) {
                result.append(Component.literal(template.substring(cursor, matcher.start())));
            }
            String conversion = matcher.group(4);
            if ("%".equals(conversion)) {
                result.append(Component.literal("%"));
            } else {
                String explicitPos = matcher.group(1);
                int idx = explicitPos != null ? Integer.parseInt(explicitPos) - 1 : nextArgIndex++;
                if (args != null && idx >= 0 && idx < args.length && args[idx] != null) {
                    Object arg = args[idx];
                    boolean simpleTextPlaceholder =
                        ("s".equals(conversion) || "d".equals(conversion))
                            && (matcher.group(2) == null || matcher.group(2).isEmpty())
                            && matcher.group(3) == null;
                    if (arg instanceof Component comp && simpleTextPlaceholder) {
                        result.append(toUkrainian(comp));
                    } else if (simpleTextPlaceholder) {
                        result.append(Component.literal(String.valueOf(arg)));
                    } else {
                        String spec = buildSimpleFormatSpec(matcher);
                        try {
                            Object fmtArg = arg instanceof Component comp ? toUkrainian(comp).getString() : arg;
                            result.append(Component.literal(String.format(Locale.ROOT, spec, fmtArg)));
                        } catch (IllegalFormatException ignored) {
                            result.append(Component.literal(String.valueOf(arg)));
                        }
                    }
                } else {
                    result.append(Component.literal(matcher.group()));
                }
            }
            cursor = matcher.end();
        }

        if (cursor < template.length()) {
            result.append(Component.literal(template.substring(cursor)));
        }
        return result;
    }

    private static String buildSimpleFormatSpec(Matcher matcher) {
        StringBuilder sb = new StringBuilder("%");
        if (matcher.group(2) != null) {
            sb.append(matcher.group(2));
        }
        if (matcher.group(3) != null) {
            sb.append(matcher.group(3));
        }
        sb.append(matcher.group(4));
        return sb.toString();
    }

    private static Map<String, String> getUkMap() {
        Map<String, String> existing = ukTranslations;
        if (existing != null) {
            return existing;
        }
        Minecraft mc = Minecraft.getInstance();
        ResourceManager rm = mc != null ? mc.getResourceManager() : null;
        Map<String, String> loaded = loadUkMap(rm);
        if (rm != null) {
            ukTranslations = loaded;
        }
        return loaded;
    }

    private static Map<String, String> loadUkMap(ResourceManager rm) {
        Map<String, String> map = new HashMap<>();

        // Read full ResourceManager stack so Epic Fight's base uk_ua.json loads first,
        // followed by SwampWanderer overrides and Weapons of Miracles translations.
        if (rm != null) {
            loadFromResourceManager(rm, "epicfight", map);
            loadFromResourceManager(rm, "wom", map);
            loadFromResourceManager(rm, SwampWandererMod.MODID, map);
        } else {
            ClassLoader cl = ProgressionLocalization.class.getClassLoader();
            loadClasspathResources(cl, "assets/epicfight/lang/uk_ua.json", map);
            loadClasspathResources(cl, "assets/wom/lang/uk_ua.json", map);
            loadClasspathResources(cl, "assets/swampwanderer/lang/uk_ua.json", map);
        }

        // Explicitly apply SwampWanderer's own mod-file JSONs last so its overrides always win
        // even across JPMS module boundaries.
        loadFromOwnModFile(map, "assets", "epicfight", "lang", "uk_ua.json");
        loadFromOwnModFile(map, "assets", "wom", "lang", "uk_ua.json");
        loadFromOwnModFile(map, "assets", SwampWandererMod.MODID, "lang", "uk_ua.json");

        return Collections.unmodifiableMap(map);
    }

    private static void loadFromResourceManager(ResourceManager rm, String namespace, Map<String, String> target) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(namespace, "lang/uk_ua.json");
        List<Resource> stack = rm.getResourceStack(id);
        for (Resource res : stack) {
            try (InputStream is = res.open()) {
                mergeJsonStream(is, target, res.sourcePackId() + ":" + id);
            } catch (IOException ex) {
                LOGGER.debug("Skipping unreadable lang resource {} ({}): {}", id, res.sourcePackId(), ex.getMessage());
            }
        }
    }

    private static void loadFromOwnModFile(Map<String, String> target, String... pathParts) {
        IModFileInfo info = ModList.get().getModFileById(SwampWandererMod.MODID);
        if (info == null) {
            return;
        }
        Path path = info.getFile().findResource(pathParts);
        if (path != null && Files.isRegularFile(path)) {
            try (InputStream is = Files.newInputStream(path)) {
                mergeJsonStream(is, target, path.toString());
            } catch (IOException ex) {
                LOGGER.warn("Failed to read bundled lang {}: {}", path, ex.getMessage());
            }
        }
    }

    private static void loadClasspathResources(ClassLoader cl, String resourcePath, Map<String, String> target) {
        if (cl == null) {
            return;
        }
        try {
            Enumeration<URL> urls = cl.getResources(resourcePath);
            while (urls.hasMoreElements()) {
                URL url = urls.nextElement();
                try (InputStream is = url.openStream()) {
                    mergeJsonStream(is, target, url.toString());
                } catch (IOException ex) {
                    LOGGER.debug("Skipping unreadable lang URL {}: {}", url, ex.getMessage());
                }
            }
        } catch (IOException ex) {
            LOGGER.debug("Failed to enumerate resources {}: {}", resourcePath, ex.getMessage());
        }
    }

    private static void mergeJsonStream(InputStream is, Map<String, String> target, String sourceLabel) {
        try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
            Map<String, String> parsed = GSON.fromJson(reader, MAP_TYPE);
            if (parsed != null) {
                target.putAll(parsed);
            }
        } catch (Exception ex) {
            LOGGER.warn("Invalid JSON in lang resource {}: {}", sourceLabel, ex.getMessage());
        }
    }
}
