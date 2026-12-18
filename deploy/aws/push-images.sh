#!/bin/sh
# Build the three images and push them to ECR.
#
#   AWS_REGION=us-east-1 ./deploy/aws/push-images.sh [tag]
#   AWS_REGION=us-east-1 PLATFORM=linux/arm64 ./deploy/aws/push-images.sh   # EC2 Graviton (t4g)
#
# PLATFORM defaults to linux/amd64 (ECS Fargate X86_64). AWS_PROFILE is honoured.
# Needs Docker and the AWS CLI signed in. The tag defaults to the current git
# commit. ECR repositories are created on first use.
set -eu
cd "$(dirname "$0")/../.."

REGION=${AWS_REGION:?Set AWS_REGION, e.g. AWS_REGION=eu-west-1}
ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
REGISTRY="$ACCOUNT.dkr.ecr.$REGION.amazonaws.com"
TAG=${1:-$(git rev-parse --short HEAD)}
PLATFORM=${PLATFORM:-linux/amd64}

aws ecr get-login-password --region "$REGION" | docker login --username AWS --password-stdin "$REGISTRY"

for service in backend simple-backend frontend; do
  repo="northgate-$service"
  aws ecr describe-repositories --region "$REGION" --repository-names "$repo" > /dev/null 2>&1 \
    || aws ecr create-repository --region "$REGION" --repository-name "$repo" \
         --image-scanning-configuration scanOnPush=true > /dev/null
  docker build --platform "$PLATFORM" -t "$REGISTRY/$repo:$TAG" "prueba/src/$service"
  docker push "$REGISTRY/$repo:$TAG"
done

echo "Pushed tag $TAG to $REGISTRY/northgate-{backend,simple-backend,frontend}"
echo "Registry: $REGISTRY  Tag: $TAG  Platform: $PLATFORM"
