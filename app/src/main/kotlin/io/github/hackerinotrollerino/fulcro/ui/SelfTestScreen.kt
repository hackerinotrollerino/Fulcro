package io.github.hackerinotrollerino.fulcro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.hackerinotrollerino.fulcro.core.Area
import io.github.hackerinotrollerino.fulcro.core.Catalog
import io.github.hackerinotrollerino.fulcro.core.SelfTest

@Composable
fun SelfTestScreen(padding: PaddingValues, onClose: () -> Unit, onDone: (Map<Area, Int>) -> Unit) {
    var answers by remember { mutableStateOf(emptyMap<Area, Int>()) }
    var index by remember { mutableStateOf(0) }
    val step = SelfTest.steps[index]
    fun go(result: Map<Area, Int>) {
        answers = result
        if (index < SelfTest.steps.lastIndex) index++ else onDone(result)
    }
    Column(Modifier.fillMaxSize().padding(padding)) {
        Row(Modifier.padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(step.title, style = MaterialTheme.typography.titleLarge)
                Note("Prova ${index + 1} di ${SelfTest.steps.size}. Fermati se senti fastidio.")
            }
            IconButton(onClose) { Icon(Icons.Filled.Close, "Chiudi il test") }
        }
        StageView(Catalog.get(step.exerciseId), Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp))
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(10.dp)) {
            Text(step.how, style = MaterialTheme.typography.bodyLarge)
            step.answers.forEach { a ->
                OutlinedButton({ go(answers + (step.area to a.score)) }, Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(a.label) }
            }
            TextButton({ go(answers - step.area) }, Modifier.align(Alignment.CenterHorizontally)) { Text("Salta questa prova") }
        }
    }
}
