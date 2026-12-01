// Plugin settings must be usable from a `.sbt` file, this fails to load if `autoImport` is not accessible.
// Regression test for `private object autoImport` (commit d93a3f6).

name         := "simple"
version      := "0.1"
scalaVersion := "2.12.21"
exportJars   := true

enablePlugins(SBTInstall4J)
install4jProjectFile       := "installer/simple.install4j"
install4jVerbose           := true
install4jRelease           := version.value
install4jCompilerVariables := Map("foo" -> "bar", "company" -> "Foo, Inc.")
install4jExtraOptions      := Seq("--test")

lazy val checkSettings = taskKey[Unit]("Check that plugin settings have the expected values")
checkSettings := {
  assert(install4jProjectFile.value == "installer/simple.install4j", install4jProjectFile.value)
  assert(install4jVerbose.value)
  assert(install4jRelease.value == "0.1", install4jRelease.value)
  assert(
    install4jCompilerVariables.value == Map("foo" -> "bar", "company" -> "Foo, Inc."),
    install4jCompilerVariables.value
  )
  assert(install4jExtraOptions.value == Seq("--test"), install4jExtraOptions.value)
  val libDir = file(install4jDependedJarsDir.value)
  assert(libDir == crossTarget.value / "lib", libDir)
  val compiler = install4jcFile.value.getName
  assert(compiler == "install4jc" || compiler == "install4jc.exe", compiler)
}

lazy val checkVarFile = taskKey[Unit]("Check that compiler variables are passed to install4jc in a variables file")
checkVarFile := {
  val calls  = IO.readLines(baseDirectory.value / "install4jc-calls.txt")
  val option = "--var-file=UTF-8:"
  val path   = calls.last.split(" ").find(_.startsWith(option)).map(_.stripPrefix(option))
  assert(path.isDefined, s"No $option in: ${calls.last}")
  val content = IO.read(file(path.get), IO.utf8)
  assert(content == "foo=bar\ncompany=Foo, Inc.\n", content)
}
