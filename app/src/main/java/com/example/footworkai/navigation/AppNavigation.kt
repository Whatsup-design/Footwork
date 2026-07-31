package com.example.footworkai.navigation

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.footworkai.components.BottomNavigationBar
import com.example.footworkai.ui.auth.LoginScreen
import com.example.footworkai.ui.auth.SplashScreen
import com.example.footworkai.ui.home.HomeScreen
import com.example.footworkai.ui.profile.ProfileScreen
import com.example.footworkai.ui.progress.ProgressScreen
import com.example.footworkai.ui.training.SportSelectionScreen
import com.example.footworkai.ui.training.TrainingScreen
import com.example.footworkai.feature.readyposition.ReadyPositionScreen
import com.example.footworkai.feature.skeletontest.SkeletonTestScreen
import com.example.footworkai.feature.splitstep.SplitStepScreen
import com.example.footworkai.feature.continuoussplit.ContinuousSplitStepScreen

private object Route { const val Splash = "splash"; const val Login = "login"; const val Home = "home"; const val Sports = "sports"; const val Training = "training"; const val BodyPosition = "body-position"; const val SplitStep = "split-step"; const val ContinuousSplit = "continuous-split"; const val SkeletonTest = "skeleton-test"; const val Progress = "progress"; const val Profile = "profile" }

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    NavHost(navController, startDestination = Route.Splash) {
        composable(Route.Splash) { SplashScreen { navController.navigate(Route.Login) { popUpTo(Route.Splash) { inclusive = true } } } }
        composable(Route.Login) { LoginScreen { navController.navigate(Route.Home) { popUpTo(Route.Login) { inclusive = true } } } }
        composable(Route.Home) { MainScaffold(navController) { padding ->
            HomeScreen(
                onStartTraining = { navController.navigate(Route.Sports) },
                onCameraTest = { navController.navigate(Route.SkeletonTest) },
                modifier = Modifier.padding(padding)
            )
        } }
        composable(Route.Sports) { MainScaffold(navController) { padding -> SportSelectionScreen({ navController.navigate(Route.Training) }, Modifier.padding(padding)) } }
        composable(Route.Training) { MainScaffold(navController) { padding ->
            TrainingScreen(
                onBodyPosition = { navController.navigate(Route.BodyPosition) },
                onSplitStep = { navController.navigate(Route.SplitStep) },
                onContinuousSplit = { navController.navigate(Route.ContinuousSplit) },
                modifier = Modifier.padding(padding)
            )
        } }
        composable(Route.BodyPosition) { ReadyPositionScreen { navController.popBackStack() } }
        composable(Route.SplitStep) { SplitStepScreen { navController.popBackStack() } }
        composable(Route.ContinuousSplit) { ContinuousSplitStepScreen { navController.popBackStack() } }
        composable(Route.SkeletonTest) { SkeletonTestScreen { navController.popBackStack() } }
        composable(Route.Progress) { MainScaffold(navController) { padding -> ProgressScreen(Modifier.padding(padding)) } }
        composable(Route.Profile) { MainScaffold(navController) { padding -> ProfileScreen({ navController.navigate(Route.Login) { popUpTo(Route.Home) { inclusive = true } } }, Modifier.padding(padding)) } }
    }
}

@Composable
private fun MainScaffold(navController: NavHostController, content: @Composable (PaddingValues) -> Unit) {
    val entry by navController.currentBackStackEntryAsState()
    Scaffold(modifier = Modifier.fillMaxSize(), bottomBar = {
        BottomNavigationBar(entry?.destination?.route) { route ->
            navController.navigate(route) { popUpTo(navController.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true; restoreState = true }
        }
    }) { padding -> content(padding) }
}
