package com.raviranjan.os.service;
import java.util.*;
import java.util.regex.*;
/** Hashtag/mention extraction from post text (Phase B). Pure functions;
 *  rendering stays text-only on the client (XSS-safe), links are built
 *  from these validated tokens. */
public final class SocialText {
 private SocialText(){}
 private static final Pattern HASHTAG = Pattern.compile("(?<![\\w#])#([A-Za-z][A-Za-z0-9_-]{0,49})");
 private static final Pattern MENTION = Pattern.compile("(?<![\\w@])@([a-z0-9_]{3,30})");
 public static List<String> hashtags(String body){ return extract(HASHTAG, body, true); }
 public static List<String> mentions(String body){ return extract(MENTION, body, false); }
 private static List<String> extract(Pattern p, String body, boolean lower){
  if (body == null || body.isBlank()) return List.of();
  LinkedHashSet<String> out = new LinkedHashSet<>();
  Matcher m = p.matcher(body);
  while (m.find() && out.size() < 20) out.add(lower ? m.group(1).toLowerCase(Locale.ROOT) : m.group(1));
  return List.copyOf(out);
 }
}
