package io.github.yuntumusic.direct;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import java.util.*;

/** Independent sidebar entry, recommendation previews and queue lifecycle with local audio. */
public final class HeartPlaybackTest extends MediaOutputTest {
  private View navigation(String name) {
    return label(activity.getWindow().getDecorView(), name);
  }

  private LinearLayout rows() throws Exception {
    return (LinearLayout) get(activity, "rows");
  }

  private TextView findText(View view, String prefix) {
    if (view instanceof TextView && ((TextView) view).getText().toString().startsWith(prefix))
      return (TextView) view;
    if (view instanceof ViewGroup) {
      ViewGroup group = (ViewGroup) view;
      for (int i = 0; i < group.getChildCount(); i++) {
        TextView found = findText(group.getChildAt(i), prefix);
        if (found != null) return found;
      }
    }
    return null;
  }

  private void tap(final String name) {
    ui(
        new Work() {
          public void run() {
            View view = navigation(name);
            if (view == null) view = findText(activity.getWindow().getDecorView(), name);
            if (view == null || !view.isEnabled() || !view.performClick())
              throw new AssertionError("Cannot click " + name);
          }
        });
  }

  private void previewCases() throws Exception {
    check(
        "heart and personal FM are adjacent sidebar entries",
        new Check() {
          public boolean ok() {
            View fm = navigation("私人 FM"), heart = navigation("心动播放");
            return fm != null
                && heart != null
                && fm.getParent() == heart.getParent()
                && heart.getTop() >= fm.getBottom()
                && heart.getHeight() > 0
                && navigation("设置").isShown();
          }
        });
    tap("心动播放");
    check(
        "logged out heart page offers QR login",
        new Check() {
          public boolean ok() throws Exception {
            return findText(rows(), "扫码登录") != null && service.current() == null;
          }
        });
    FixtureTransport.install(context);
    tap("重试");
    check(
        "heart preview follows batch size without starting playback",
        new Check() {
          public boolean ok() throws Exception {
            return rows().getChildCount() == 10
                && service.current() == null
                && findText(rows().getChildAt(0), "推荐") != null
                && findText(rows(), "红心歌曲") == null;
          }
        });
    screenshot("heart-preview.png");
    tap("播放全部");
    check(
        "play all follows the entire fixture response in order without injected likes",
        new Check() {
          public boolean ok() {
            ArrayList<Track> queue = service.tracks();
            if (queue.size() != 10) return false;
            for (int i = 0; i < queue.size(); i++) {
              String expected = i < 2 ? "499" : String.valueOf(9999 + i);
              if (!expected.equals(queue.get(i).id)) return false;
            }
            return service.isHeart()
                && service.isPlaying()
                && queue.get(0) == service.current()
                && navigation("喜欢当前歌曲") != null
                && navigation("喜欢当前歌曲").isEnabled()
                && navigation("心动播放 · 按推荐顺序续播") != null;
          }
        });
    tap("喜欢当前歌曲");
    check(
        "liking a recommendation updates every occurrence",
        new Check() {
          public boolean ok() throws Exception {
            return navigation("取消喜欢当前歌曲") != null
                && findText(rows().getChildAt(0), "红心歌曲") != null
                && findText(rows().getChildAt(1), "红心歌曲") != null
                && findText(rows().getChildAt(2), "推荐") != null;
          }
        });
    screenshot("heart-playing.png");
    final ArrayList<Track> first = service.tracks();
    tap("换一批");
    check(
        "new preview leaves current queue playing",
        new Check() {
          public boolean ok() throws Exception {
            return rows().getChildCount() == 10
                && findText(rows().getChildAt(0), "红心歌曲") != null
                && findText(rows().getChildAt(1), "红心歌曲") != null
                && service.isPlaying()
                && service.tracks().equals(first);
          }
        });
    ui(
        new Work() {
          public void run() throws Exception {
            rows().getChildAt(1).performClick();
          }
        });
    check(
        "refresh keeps prior IDs and selects the tapped occurrence",
        new Check() {
          public boolean ok() {
            ArrayList<Track> next = service.tracks();
            return service.isHeart()
                && service.isPlaying()
                && first.get(0).id.equals(next.get(0).id)
                && first.get(0).id.equals(next.get(1).id)
                && !first.get(2).id.equals(next.get(2).id)
                && next.get(1) == service.current();
          }
        });
    tap("播放列表");
    checkQueuePosition(1);
    ui(
        new Work() {
          public void run() {
            service.select(0);
          }
        });
    checkQueuePosition(0);
    tap("下一首");
    checkQueuePosition(1);
    tap("私人 FM");
    check(
        "FM preview is independent of the active heart queue",
        new Check() {
          public boolean ok() throws Exception {
            return rows().getChildCount() == 10 && service.isHeart() && service.isPlaying();
          }
        });
    tap("播放全部");
    check(
        "FM takes over only when requested",
        new Check() {
          public boolean ok() {
            return !service.isHeart()
                && service.isPlaying()
                && "私人 FM".equals(service.queueStatus());
          }
        });
    tap("当前播放");
  }

  private void checkQueuePosition(final int expected) throws Exception {
    check(
        "only the active duplicate is highlighted at position " + expected,
        new Check() {
          public boolean ok() throws Exception {
            if (!service.isPlaying() || service.currentIndex() != expected) return false;
            ListView list = (ListView) get(activity, "queueList");
            for (int i = 0; i < 2; i++) {
              View row = list.getAdapter().getView(i, null, list);
              if ((findText(row, "正在播放") != null) != (i == expected)) return false;
            }
            return true;
          }
        });
  }

  void heartCases(final ArrayList<Track> normal) throws Exception {
    final ArrayList<Track> history = new ArrayList<Track>();
    for (int i = 400; i < 500; i++)
      history.add(new Track(NativeApi.obj("id", i, "name", "心动测试 " + i)));
    ui(
        new Work() {
          public void run() {
            service.cycleMode(); // shuffle
            service.cycleMode(); // repeat
            service.playHeart(history, 98);
            service.cycleMode(); // ignored for recommendations
            service.next(false);
          }
        });
    check(
        "heart follows recommendation order and keeps normal repeat preference",
        new Check() {
          public boolean ok() {
            return service.isHeart()
                && "order".equals(service.mode())
                && "repeat".equals(Api.prefs(context).getString("mode", ""))
                && service.current() == history.get(99)
                && service.isPlaying();
          }
        });
    ui(
        new Work() {
          public void run() {
            service.next(false);
            service.next(true);
            service.pause();
            service.play();
            service.pause();
          }
        });
    check(
        "heart continuation retains duplicates on both sides of the boundary and respects pause",
        new Check() {
          public boolean ok() throws Exception {
            ArrayList<Track> queue = service.tracks();
            int next = queue.indexOf(history.get(99)) + 1;
            return queue.size() == 100
                && next == 90
                && "499".equals(queue.get(next - 1).id)
                && "499".equals(queue.get(next).id)
                && "499".equals(queue.get(next + 1).id)
                && queue.get(next) == service.current()
                && !service.queueLoading()
                && !service.isPlaying()
                && Boolean.TRUE.equals(get(service, "ready"))
                && Boolean.FALSE.equals(get(service, "wantsPlay"));
          }
        });
    final String[] savedId = new String[1];
    ui(
        new Work() {
          public void run() throws Exception {
            savedId[0] = service.current().id;
            service.stopPlayback();
            ((List<?>) get(service, "queue")).clear();
            set(service, "index", -1);
            set(service, "queueKind", null);
            Method restore = PlaybackService.class.getDeclaredMethod("restore");
            restore.setAccessible(true);
            restore.invoke(service);
            service.play();
          }
        });
    check(
        "heart queue resumes at the saved occurrence of a repeated track",
        new Check() {
          public boolean ok() {
            return service.isHeart()
                && service.isPlaying()
                && service.currentIndex() == 90
                && savedId[0].equals(service.current().id);
          }
        });
    ui(
        new Work() {
          public void run() throws Exception {
            ArrayList<Track> blocked = new ArrayList<Track>();
            blocked.add(new Track(NativeApi.obj("id", 999, "name", "无音源")));
            service.playHeart(blocked, 0);
          }
        });
    check(
        "unavailable heart tail advances to a new batch",
        new Check() {
          public boolean ok() {
            return service.isHeart() && service.isPlaying() && !"999".equals(service.current().id);
          }
        });
    ui(
        new Work() {
          public void run() {
            service.select(service.tracks().size() - 1);
            service.next(true);
            service.playQueue(normal, 0, false, "", 0, false);
            if (!"repeat".equals(service.mode())) throw new AssertionError("repeat lost");
            service.cycleMode(); // order
          }
        });
    check(
        "replacing heart queue cancels continuation",
        new Check() {
          public boolean ok() {
            return !service.isHeart()
                && !service.queueLoading()
                && service.tracks().equals(normal)
                && service.isPlaying();
          }
        });
  }

  public void onStart() {
    Bundle result = new Bundle();
    try {
      context = getTargetContext();
      FixtureTransport.install(context);
      NativeApi.get(context).request("POST", "/v1/logout");
      Api.prefs(context).edit().putInt("fmCount", 10).putString("mode", "order").commit();
      activity =
          (MainActivity)
              startActivitySync(
                  new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      check(
          "service binds",
          new Check() {
            public boolean ok() throws Exception {
              service = (PlaybackService) get(activity, "service");
              return service != null;
            }
          });
      previewCases();
      heartCases(service.tracks());
      result.putString("stream", "\nPASS " + passed.size() + " heart checks\n" + passed + "\n");
      finish(Activity.RESULT_OK, result);
    } catch (Throwable t) {
      result.putString("stream", "\nFAIL after " + passed.size() + ": " + t + "\n" + passed + "\n");
      finish(Activity.RESULT_CANCELED, result);
    }
  }
}
