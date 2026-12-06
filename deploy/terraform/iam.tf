data "aws_iam_policy_document" "ec2_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ec2.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "node" {
  name               = "cloudstore-${var.env}-node"
  assume_role_policy = data.aws_iam_policy_document.ec2_assume.json
}

resource "aws_iam_instance_profile" "node" {
  name = "cloudstore-${var.env}-node"
  role = aws_iam_role.node.name
}

# Services read and write file objects in the bucket.
data "aws_iam_policy_document" "files" {
  statement {
    actions = [
      "s3:GetObject", "s3:PutObject", "s3:DeleteObject",
      "s3:AbortMultipartUpload", "s3:ListMultipartUploadParts",
    ]
    resources = ["${aws_s3_bucket.files.arn}/*"]
  }
  statement {
    actions   = ["s3:ListBucket", "s3:ListBucketMultipartUploads"]
    resources = [aws_s3_bucket.files.arn]
  }
}

resource "aws_iam_role_policy" "files" {
  name   = "files-bucket"
  role   = aws_iam_role.node.id
  policy = data.aws_iam_policy_document.files.json
}

# The AWS Load Balancer Controller creates the ALB and its target groups.
resource "aws_iam_role_policy_attachment" "lb_controller" {
  role       = aws_iam_role.node.name
  policy_arn = aws_iam_policy.lb_controller.arn
}

resource "aws_iam_policy" "lb_controller" {
  name   = "cloudstore-${var.env}-lb-controller"
  policy = file("${path.module}/policies/aws-load-balancer-controller.json")
}
