package com.contraption.machine.ui

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.contraption.machine.R

class MainActivity : AppCompatActivity() {

    private lateinit var game: GameView
    private lateinit var btnPlay: Button
    private lateinit var txtLevel: TextView
    private lateinit var txtGoal: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        game = findViewById(R.id.gameView)
        btnPlay = findViewById(R.id.btnPlay)
        txtLevel = findViewById(R.id.txtLevel)
        txtGoal = findViewById(R.id.txtGoal)

        val btnReset: Button = findViewById(R.id.btnReset)
        val btnRotate: Button = findViewById(R.id.btnRotate)
        val btnDelete: Button = findViewById(R.id.btnDelete)
        val btnPrev: Button = findViewById(R.id.btnPrev)
        val btnNext: Button = findViewById(R.id.btnNext)

        game.onLevelChanged = { level ->
            runOnUiThread {
                txtLevel.text = level.name
                txtGoal.text = level.goal
            }
        }
        game.onRunningChanged = { running ->
            runOnUiThread {
                btnPlay.text = getString(if (running) R.string.pause else R.string.play)
            }
        }
        game.onSolved = {
            runOnUiThread {
                Toast.makeText(this, R.string.solved, Toast.LENGTH_SHORT).show()
            }
        }

        btnPlay.setOnClickListener { game.togglePlay() }
        btnReset.setOnClickListener { game.resetToBuild() }
        btnRotate.setOnClickListener { game.rotateSelected() }
        btnDelete.setOnClickListener { game.deleteSelected() }
        btnPrev.setOnClickListener { game.prevLevel() }
        btnNext.setOnClickListener { game.nextLevel() }
    }
}
