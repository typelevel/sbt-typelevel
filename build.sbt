import org.typelevel.sbt.gha.{PermissionScope, PermissionValue, Permissions}
import com.typesafe.tools.mima.core._
ThisBuild / tlBaseVersion := "0.8"
ThisBuild / crossScalaVersions := Seq("2.12.21", "3.9.0")
ThisBuild / scalaVersion := "2.12.21"
ThisBuild / developers ++= List(
  tlGitHubDev("armanbilge", "Arman Bilge"),
  tlGitHubDev("rossabaker", "Ross A. Baker"),
  tlGitHubDev("ChristopherDavenport", "Christopher Davenport"),
  tlGitHubDev("djspiewak", "Daniel Spiewak")
)
ThisBuild / startYear := Some(2022)

val temurin17 = JavaSpec.temurin("17")

ThisBuild / githubWorkflowJavaVersions ++= Seq(
  JavaSpec(JavaSpec.Distribution.GraalVM("22.3.2"), "17"),
  JavaSpec.graalvm("21"),
  JavaSpec.corretto("17"),
  JavaSpec.semeru("17")
)

val macOS = "macos-latest"

ThisBuild / githubWorkflowUseSbtThinClient := true

// The old plugin repo is required for mima compatibility checks
ThisBuild / resolvers += Resolver.sbtPluginRepo("releases")

ThisBuild / githubWorkflowOSes ++= Seq(macOS, "windows-2022")

ThisBuild / githubWorkflowBuildMatrixExclusions ++= {
  for {
    java <- githubWorkflowJavaVersions.value.tail
    os <- githubWorkflowOSes.value.tail
  } yield MatrixExclude(Map("java" -> java.render, "os" -> os))
}

ThisBuild / githubWorkflowPublishTimeoutMinutes := Some(45)
ThisBuild / githubWorkflowPublishNeeds += "validate-steward"

ThisBuild / githubWorkflowBuild ++= Seq(
  WorkflowStep.Sbt(
    List("scripted"),
    name = Some("sbt scripted tests")
  ),
  WorkflowStep.Run(
    List("pwd"),
    workingDirectory = Some("project")
  ),
  WorkflowStep.Run(
    List("exit 1"),
    continueOnError = true
  )
)

ThisBuild / githubWorkflowAddedJobs ++= Seq(
  WorkflowJob(
    "greeter",
    "Generate some output",
    scalas = Nil,
    javas = Nil,
    steps = List(
      WorkflowStep.Run(
        List("""echo "msg=Hello" >> "$GITHUB_OUTPUT""""),
        id = Some("greet")
      )
    ),
    outputs = Map("greeting" -> "steps.greet.outputs.msg")
  ),
  WorkflowJob(
    "consume-output",
    "Consume output from greeter job",
    scalas = Nil,
    javas = Nil,
    needs = List("greeter"),
    cond = Some("${{ needs.greeter.outputs.greeting != 'Hello' }}"),
    steps = List(
      WorkflowStep.Run(
        List("exit 1")
      )
    )
  )
)

// TODO: Zainab - Hack to skip scaladoc generation for Scala 3, as this fails.
// ThisBuild / githubWorkflowBuild ~= {
//   _.map(step =>
//     if (step.name.exists(_ == "Generate API documentation")) {
//       val existingCond = step.cond.fold("")(_ + " &&")
//       val scala2Cond = s"$existingCond matrix.scala == '2.12'"
//       step.withCond(Some(scala2Cond))
//     } else step)
// }

ThisBuild / mergifyStewardConfig ~= {
  _.map(_.withMergeMinors(true).withAuthor("typelevel-steward[bot]"))
}
ThisBuild / mergifySuccessConditions += MergifyCondition.Custom("#approved-reviews-by>=1")
ThisBuild / mergifyLabelPaths += { "docs" -> file("docs") }
ThisBuild / mergifyLabelPaths ~= { _ - "unidoc" }
ThisBuild / mergifyPrRules += MergifyPrRule(
  "assign scala-steward's PRs for review",
  List(MergifyCondition.Custom("author=typelevel-steward[bot]")),
  List(
    MergifyAction.RequestReviews.fromUsers("armanbilge")
  )
)
ThisBuild / mergifyRequiredJobs ++= Seq("validate-steward", "site")

ThisBuild / githubWorkflowPermissions := Some(Permissions.Specify.defaultPermissive)

val MunitVersion = "1.3.6"

lazy val sbtTypelevel = tlCrossRootProject.aggregate(
  kernel,
  noPublish,
  settings,
  github,
  githubActions,
  mergify,
  versioning,
  mima,
  sonatype,
  scalafix,
  ciSigning,
  sonatypeCiRelease,
  ci,
  core,
  ciRelease,
  site,
  unidoc,
  docs
)

lazy val sbt2Settings = Seq(
  scalaVersion := "2.12.21",
  crossScalaVersions := Seq("2.12.21", "3.9.0"),
  (pluginCrossBuild / sbtVersion) := {
    scalaBinaryVersion.value match {
      case "2.12" => "1.11.7"
      case _ => "2.1.0"
    }
  },
  tlVersionIntroduced := Map("3" -> "0.9.0")
)

lazy val kernel = project
  .in(file("kernel"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-kernel",
    libraryDependencies += "org.scalameta" %% "munit" % MunitVersion % Test,
    sbt2Settings
  )

lazy val noPublish = project
  .in(file("no-publish"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-no-publish",
    sbt2Settings
  )

lazy val settings = project
  .in(file("settings"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-settings",
    sbt2Settings
  )
  .dependsOn(kernel)

lazy val github = project
  .in(file("github"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-github",
    sbt2Settings
  )
  .dependsOn(kernel)

lazy val githubActions = project
  .in(file("github-actions"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-github-actions",
    mimaBinaryIssueFilters ++= Seq(
      ProblemFilters.exclude[DirectMissingMethodProblem]("org.typelevel.sbt.gha.*#Impl.*"),
      ProblemFilters.exclude[DirectMissingMethodProblem]("org.typelevel.sbt.gha.*#*#Impl.*"),
      ProblemFilters.exclude[MissingTypesProblem]("org.typelevel.sbt.gha.*$Impl$"),
      ProblemFilters.exclude[MissingTypesProblem]("org.typelevel.sbt.gha.*$*$Impl$")
    ),
    sbt2Settings
  )

lazy val mergify = project
  .in(file("mergify"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-mergify",
    tlVersionIntroduced := Map("2.12" -> "0.4.6"),
    sbt2Settings
  )
  .dependsOn(githubActions)

lazy val versioning = project
  .in(file("versioning"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-versioning",
    sbt2Settings
  )
  .dependsOn(kernel)

lazy val mima = project
  .in(file("mima"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-mima",
    sbt2Settings
  )
  .dependsOn(kernel)

lazy val sonatype = project
  .in(file("sonatype"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-sonatype",
    sbt2Settings
  )
  .dependsOn(kernel)

lazy val scalafix = project
  .in(file("scalafix"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-scalafix",
    tlVersionIntroduced := Map("2.12" -> "0.4.10"),
    sbt2Settings
  )
  .dependsOn(noPublish)

lazy val ciSigning = project
  .in(file("ci-signing"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-ci-signing",
    sbt2Settings
  )
  .dependsOn(githubActions)

lazy val sonatypeCiRelease = project
  .in(file("sonatype-ci-release"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-sonatype-ci-release",
    sbt2Settings
  )
  .dependsOn(sonatype, githubActions)

lazy val ci = project
  .in(file("ci"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-ci",
    sbt2Settings
  )
  .dependsOn(noPublish, kernel, githubActions)

lazy val ciRelease = project
  .in(file("ci-release"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-ci-release",
    sbt2Settings
  )
  .dependsOn(
    noPublish,
    github,
    versioning,
    mima,
    ci,
    sonatypeCiRelease,
    ciSigning
  )

lazy val core = project
  .in(file("core"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel",
    sbt2Settings
  )
  .dependsOn(
    ciRelease,
    settings
  )
  .settings(
    scriptedLaunchOpts ++= Seq("-Xmx1024M", "-Dplugin.version=" + version.value),
    scriptedBufferLog := false,
    scriptedSbt := {
      scalaBinaryVersion.value match {
        case "2.12" => "1.13.1"
        case _ => (pluginCrossBuild / sbtVersion).value
      }
    }
  )

lazy val site = project
  .in(file("site"))
  .enablePlugins(SbtPlugin)
  .settings(
    name := "sbt-typelevel-site",
    sbt2Settings
  )
  .dependsOn(kernel, github, githubActions, noPublish)

lazy val unidoc = project
  .in(file("unidoc"))
  .enablePlugins(TypelevelUnidocPlugin)
  .settings(
    name := "sbt-typelevel-docs"
  )

lazy val docs = project
  .in(file("mdocs"))
  .enablePlugins(TypelevelSitePlugin)
  .settings(
    laikaConfig ~= { _.withRawContent },
    tlSiteApiPackage := Some("org.typelevel.sbt"),
    tlSiteHelium ~= {
      import laika.helium.config._
      _.site.mainNavigation(appendLinks = Seq(
        ThemeNavigationSection(
          "Related Projects",
          TextLink.external("https://github.com/typelevel/typelevel.g8", "typelevel.g8"),
          TextLink.external("https://www.scala-sbt.org/", "sbt"),
          TextLink
            .external("https://github.com/portable-scala/sbt-crossproject", "sbt-crossproject"),
          TextLink.external("https://github.com/scala-garden/mima", "MiMa"),
          TextLink.external("https://scalameta.org/mdoc/", "mdoc"),
          TextLink.external("https://typelevel.org/Laika/", "Laika"),
          TextLink.external("https://github.com/sbt/sbt-unidoc", "sbt-unidoc"),
          TextLink.external(
            "https://github.com/scalacenter/sbt-dependency-submission",
            "sbt-dependency-submission"),
          TextLink
            .external("https://github.com/scala-steward-org/scala-steward", "Scala Steward")
        )
      ))
    },
    mdocVariables ++= {
      import java.time._

      val startYear = YearMonth.now().getYear.toString

      val latestScalaJSVersion =
        LatestVersion("org.scala-js", "scalajs-library_2.13", scalaJSVersion)
      val latestNativeVersion =
        LatestVersion("org.scala-native", "nativelib_native0.5_3", nativeVersion)

      Map(
        "START_YEAR" -> startYear,
        "LATEST_SJS_VERSION" -> latestScalaJSVersion,
        "LATEST_NATIVE_VERSION" -> latestNativeVersion
      )
    }
  )
