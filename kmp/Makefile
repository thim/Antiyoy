# Antiyoy (KMP/KorGE) — build e deploy no Cloudflare Pages.
#
#   make deploy               build JS de produção e publica em produção (branch $(BRANCH))
#   make deploy TARGET=wasm   o mesmo, com a versão WebAssembly
#   make preview              publica uma prévia (URL própria, não mexe em produção)
#   make serve                serve localmente a pasta que seria publicada
#
# Autenticação do wrangler: `npx wrangler login` uma vez, ou as variáveis de ambiente
# CLOUDFLARE_API_TOKEN (permissão "Cloudflare Pages: Edit") e CLOUDFLARE_ACCOUNT_ID.

PROJECT ?= antiyoy
TARGET  ?= js
BRANCH  ?= main
PORT    ?= 8814

GRADLE   ?= ./gradlew --no-daemon -q
WRANGLER ?= npx --yes wrangler@4

ifeq ($(TARGET),js)
  GRADLE_TASK := jsBrowserDistribution
  DIST        := build/dist/js/productionExecutable
else ifeq ($(TARGET),wasm)
  GRADLE_TASK := wasmJsBrowserDistribution
  DIST        := build/dist/wasmJs/productionExecutable
else
  $(error TARGET deve ser js ou wasm, não "$(TARGET)")
endif

# Pasta publicada: cópia da distribuição sem os source maps.
PAGES := build/pages/$(TARGET)
# Branch e commit do git, mostrados no painel do Cloudflare para cada deploy.
GIT_COMMIT  := $(shell git rev-parse --short HEAD 2>/dev/null)
GIT_MESSAGE := $(shell git log -1 --format=%s 2>/dev/null | tr -d '"')

.DEFAULT_GOAL := help
.PHONY: help test build pages serve deploy preview project clean

help: ## Lista os alvos
	@grep -E '^[a-z-]+:.*## ' $(MAKEFILE_LIST) | awk -F':.*## ' '{printf "  %-10s %s\n", $$1, $$2}'
	@echo "  Variáveis: TARGET=$(TARGET) (js|wasm)  PROJECT=$(PROJECT)  BRANCH=$(BRANCH)"

test: ## Roda os testes da lógica do jogo
	$(GRADLE) :core:jvmTest

build: ## Compila a versão web de produção (TARGET=js|wasm)
	$(GRADLE) $(GRADLE_TASK)

pages: build ## Prepara a pasta a publicar em build/pages/<TARGET>
	rm -rf $(PAGES)
	mkdir -p $(PAGES)
	cp -R $(DIST)/. $(PAGES)/
	find $(PAGES) -name '*.map' -delete
	@echo "Pronto para publicar: $(PAGES) ($$(du -sh $(PAGES) | cut -f1))"

serve: pages ## Serve localmente a pasta a publicar (PORT=8814)
	@echo "Abrindo em http://localhost:$(PORT)"
	cd $(PAGES) && python3 -m http.server $(PORT)

deploy: test pages ## Testa, compila e publica em produção
	$(WRANGLER) pages deploy $(PAGES) --project-name=$(PROJECT) --branch=$(BRANCH) \
		--commit-hash="$(GIT_COMMIT)" --commit-message="$(GIT_MESSAGE)" --commit-dirty=true

preview: pages ## Publica uma prévia (URL própria; produção não muda)
	$(WRANGLER) pages deploy $(PAGES) --project-name=$(PROJECT) --branch=preview-$(TARGET) \
		--commit-hash="$(GIT_COMMIT)" --commit-message="$(GIT_MESSAGE)" --commit-dirty=true

project: ## Cria o projeto no Cloudflare Pages (uma vez só)
	$(WRANGLER) pages project create $(PROJECT) --production-branch=$(BRANCH)

clean: ## Apaga as pastas preparadas para publicar
	rm -rf build/pages
