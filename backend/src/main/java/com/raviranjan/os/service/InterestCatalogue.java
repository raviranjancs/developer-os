package com.raviranjan.os.service;
import java.util.*;
/** Provisional Phase B interest catalogue (owner may rename/extend;
 *  slugs are stable once posts/users reference them). Seeded lazily
 *  into `interests` and by migration V26. */
public final class InterestCatalogue {
 private InterestCatalogue(){}
 public record Entry(String slug,String label){}
 public static final List<Entry> ENTRIES = List.of(
  new Entry("web-development","Web Development"),
  new Entry("backend","Backend"),
  new Entry("frontend","Frontend"),
  new Entry("ai-ml","AI / ML"),
  new Entry("data","Data"),
  new Entry("devops","DevOps"),
  new Entry("mobile","Mobile"),
  new Entry("open-source","Open Source"),
  new Entry("careers","Careers"),
  new Entry("startups","Startups"),
  new Entry("design","Design"),
  new Entry("security","Security"));
 public static final int MAX_USER_INTERESTS = 10;
 public static final int MAX_POST_INTERESTS = 5;
}
