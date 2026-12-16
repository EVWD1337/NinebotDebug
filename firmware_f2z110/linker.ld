ENTRY(hook_rgb_flush_trampoline)

MEMORY {
    CAVE (rx) : ORIGIN = 0x00074CA0, LENGTH = 0x0000B000
}

SECTIONS {
    .f2z_config 0x00074CA0 : {
        KEEP(*(.f2z_config))
    } > CAVE

    .text 0x00074CF0 : {
        KEEP(*(.text.hook_rgb_flush_trampoline))
        KEEP(*(.text.hook_rx_trampoline))
        *(.text*)
        *(.rodata*)
        . = ALIGN(4);
    } > CAVE

    /DISCARD/ : {
        *(.ARM.exidx*)
        *(.ARM.extab*)
        *(.comment*)
        *(.note*)
    }
}
