package kr.byeongmin.watchtower.domain.tower.vo

import kr.byeongmin.watchtower.global.port.storage.ObjectName

@JvmInline
value class TextObjectName(override val value: String) : ObjectName
