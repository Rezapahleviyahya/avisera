package com.avisera

import org.springframework.boot.fromApplication
import org.springframework.boot.with


fun main(args: Array<String>) {
	fromApplication<AviseraApplication>().with(TestcontainersConfiguration::class).run(*args)
}
