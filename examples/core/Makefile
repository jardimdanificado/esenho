CC      := gcc
CFLAGS  := -O2 -Wall -Wextra -std=c11 -I../../src/include
LDFLAGS := -L../../bin/core -Wl,-rpath,'$$ORIGIN/../../bin/core' -lesenho_wagnostic -lm

TARGETS := \
	01_lifecycle_layers_undo \
	02_brushes_strokes_curves \
	03_filters_water_transform \
	04_selection_clipboard_collections \
	05_guides_booleans_text_js \
	06_io_svg_gif_project

.PHONY: all run clean

all: $(TARGETS)

%: %.c
	$(CC) $(CFLAGS) $< $(LDFLAGS) -o $@

run: all
	mkdir -p out
	@for t in $(TARGETS); do \
		echo ""; \
		./$$t || exit 1; \
	done

clean:
	rm -rf $(TARGETS) out
