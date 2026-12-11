package br.com.gauge.wifi
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class NavigationTest {
 @get:Rule val ui=createAndroidComposeRule<Main>()
 @Test fun tabs(){
 for(s in listOf("Gauge","Firmware","Perfis","Painel","Gauge","Painel")){ui.onNodeWithContentDescription(s).performClick();ui.waitForIdle()}
 }
 @Test fun pages(){
 for(i in (2..10).toList()+1){
 ui.onNodeWithText("Tela ${if(i==1)10 else i-1} de 10").performClick()
 ui.onNodeWithText("$i   ",substring=true).performScrollTo().performClick()
 ui.onNodeWithText("Tela $i de 10").assertExists()
 }
 }
}
