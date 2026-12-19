CC      := gcc
CFLAGS  := -O2 -Wall -Wextra -std=c11 -I../../src/include
LDFLAGS := -L../../bin/core -Wl,-rpath,'$$ORIGIN/../../bin/core' -lesenho_wagnostic -lm

TARGETS := \
	01_brush_gallery_all_106 \
	02_filter_gallery_all_97 \
	03_studio_illustration_layers \
	04_selection_clipboard_transform \
	05_guides_booleans_text_js_brushes \
	06_animation_svg_io_showcase

.PHONY: all run clean

all: $(TARGETS)

%: %.c showcase_common.h
	$(CC) $(CFLAGS) $< $(LDFLAGS) -o $@

run: all
	mkdir -p out
	@for t in $(TARGETS); do \
		echo ""; \
		./$$t || exit 1; \
	done

clean:
	rm -rf $(TARGETS) out
