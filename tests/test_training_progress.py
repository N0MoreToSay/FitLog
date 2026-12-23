import os
import subprocess
import tempfile
import unittest
from pathlib import Path

JAVA = Path(__file__).resolve().parents[1] / "project/java/com/fitlog/n0moretosay"


class TrainingProgressTests(unittest.TestCase):
    # JVM org.json implementation: com.vaadin.external.google:android-json:0.0.20131108.vaadin1.
    @unittest.skipUnless(os.environ.get("FITLOG_ANDROID_JSON_JAR"),
                         "Set FITLOG_ANDROID_JSON_JAR to a JVM Android org.json jar")
    def test_progress_and_group_completion_on_jvm(self):
        json_jar = os.environ["FITLOG_ANDROID_JSON_JAR"]
        jdk = Path(os.environ["JAVA_HOME"]) / "bin" if "JAVA_HOME" in os.environ else Path()
        fixture = Path(__file__).with_name("TrainingProgressRegression.java")
        with tempfile.TemporaryDirectory() as classes:
            # Store initializes an Android Handler; its metadata preparation is not under test.
            store = Path(classes) / "Store.java"
            store.write_text("package com.fitlog.n0moretosay; final class Store { "
                             "static void prepareSet(org.json.JSONObject set, int order) {} }",
                             encoding="utf-8")
            subprocess.run([str(jdk / "javac"), "-encoding", "UTF-8", "-cp", json_jar,
                            "-d", classes, str(fixture), str(JAVA / "TrainingProgress.java"),
                            str(store)], check=True)
            classpath = os.pathsep.join((classes, json_jar))
            subprocess.run([str(jdk / "java"), "-cp", classpath,
                            "com.fitlog.n0moretosay.TrainingProgressRegression"], check=True)

    def test_training_targets_do_not_use_an_edit_cursor(self):
        pages = (JAVA / "Pages.java").read_text(encoding="utf-8")
        training = pages[pages.index("static View train("):pages.index("static View trend(")]
        rest = (JAVA / "RestService.java").read_text(encoding="utf-8")
        for name, source in (("training page", training), ("notification", rest)):
            with self.subTest(name=name):
                self.assertNotRegex(source, r"fitlog-current-(exercise|set)|selectCurrentSet\(")
                self.assertIn("TrainingProgress.firstUnchecked(", source)
        self.assertIn("TrainingProgress.nextUnchecked(", rest)

    def test_set_number_and_notification_completion_use_the_same_unit(self):
        pages = (JAVA / "Pages.java").read_text(encoding="utf-8")
        self.assertIn("mark.setOnClickListener(v -> toggleSet(h, j))", pages)
        toggle = pages[pages.index("private static void toggleSet("):pages.index("private static View stepper(")]
        self.assertIn("TrainingProgress.setUnitDone(", toggle)
        rest = (JAVA / "RestService.java").read_text(encoding="utf-8")
        complete = rest[rest.index("private boolean completeCurrentSet("):rest.index("private void remindTap(")]
        self.assertIn("TrainingProgress.setUnitDone(", complete)
