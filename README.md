# Limpa RAW

Lista arquivos .nef e .raw do seu Google Drive e move os selecionados para a lixeira.

## 1. Google Cloud (uma vez)
1. Em https://console.cloud.google.com crie um projeto.
2. APIs e serviços > Biblioteca > ative a **Google Drive API**.
3. Google Auth Platform (tela de consentimento): público **Externo**, status **Teste**,
   e adicione seu Gmail em **Usuários de teste**.
4. Em **Acesso a dados**, adicione o escopo `https://www.googleapis.com/auth/drive`.
5. Em **Clientes**, crie um cliente OAuth do tipo **Android**:
   - Pacote: `br.com.bloise.limparaw`
   - SHA-1: veja o passo 2.

Não há client ID nem segredo para colar no código: o Google identifica o app
pelo par pacote + SHA-1.

## 2. Android Studio
1. Abra a pasta `LimpaRaw` e aguarde o Gradle sync (JDK 17 ou superior).
2. Obtenha o SHA-1 de debug no terminal:

       keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android

   No Windows, o caminho é `%USERPROFILE%\.android\debug.keystore`.
   O arquivo é criado no primeiro build.
3. Rode em um aparelho com Google Play Services.

## Limites
- Só arquivos dos quais você é dono, no Meu Drive (drives compartilhados ficam fora).
- Arquivos na lixeira continuam ocupando espaço até serem excluídos em definitivo
  (o Drive faz isso após 30 dias, ou você esvazia a lixeira).
- O escopo `drive` é restrito: publicar para outras pessoas exige verificação do Google.
- O token de acesso expira (cerca de 1 hora); toque em Atualizar.

## Erros comuns
- Erro 10 / DEVELOPER_ERROR: pacote ou SHA-1 diferente do cadastrado.
- Acesso bloqueado: seu e-mail não está em Usuários de teste.
- HTTP 403 ao listar: Drive API não ativada no projeto.

## Gerar o APK sem Android Studio (GitHub Actions)
1. Crie um repositório **privado** no GitHub e envie o conteúdo desta pasta para a raiz
   (confira se `.github/workflows/apk.yml` foi junto; pastas ocultas às vezes ficam de fora).
2. Settings > Secrets and variables > Actions > New repository secret:
   nome `DEBUG_KEYSTORE_B64`, valor = conteúdo de `DEBUG_KEYSTORE_B64.txt`.
   Não envie esse arquivo para o repositório.
3. No cliente OAuth Android, use o SHA-1 dessa chave (substitui o passo do keytool):
   `BF:22:BC:C1:B4:74:B2:12:19:6F:4E:CF:DB:CC:58:8A:E2:A6:D3:13`
4. Actions > Gerar APK > Run workflow. Ao terminar, baixe o artefato `LimpaRaw-apk`,
   descompacte e instale o `app-debug.apk` no celular.
