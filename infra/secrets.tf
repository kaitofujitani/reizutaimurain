# 秘密の値。ephemeral で作り、_wo（書き込み専用）で渡すので、コードにも state にも残らない

ephemeral "random_password" "db" {
  length  = 32
  special = false # RDS のパスワードに使えない記号があるため
}

ephemeral "random_password" "jwt" {
  length  = 64
  special = false
}

resource "aws_ssm_parameter" "db_password" {
  name             = "/${var.name}/db-password"
  type             = "SecureString"
  value_wo         = ephemeral.random_password.db.result
  value_wo_version = var.secrets_version
}

resource "aws_ssm_parameter" "jwt_secret" {
  name             = "/${var.name}/jwt-secret"
  type             = "SecureString"
  value_wo         = base64encode(ephemeral.random_password.jwt.result)
  value_wo_version = var.secrets_version
}
